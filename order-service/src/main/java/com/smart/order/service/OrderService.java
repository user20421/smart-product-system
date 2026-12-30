package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.api.SortCursor;
import com.smart.common.exception.BusinessException;
import com.smart.order.controller.request.CreateOrderRequest;
import com.smart.order.controller.response.OrderItemResponse;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.cart.controller.response.CartItemResponse;
import com.smart.cart.service.CartService;
import com.smart.inventory.api.InventoryClient;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.user.api.UserClient;
import com.smart.user.api.dto.AddressDTO;
import com.smart.order.infrastructure.mapper.AfterSaleItemMapper;
import com.smart.order.infrastructure.mapper.AfterSaleItemQuantity;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.messaging.OrderExpirationEventPublisher;
import com.smart.order.infrastructure.mapper.OrderItemMapper;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.po.OrderItemEntity;
import com.smart.product.api.ProductClient;
import com.smart.product.api.dto.SkuDTO;
import com.smart.product.api.dto.SkuSpecDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final OrderPersistenceService orderPersistenceService;
    private final ProductClient productClient;
    private final CartService cartService;
    private final UserClient userClient;
    private final InventoryClient inventoryClient;
    private final RemoteCallExecutor remoteCallExecutor;
    private final OrderCancellationService orderCancellationService;
    private final OrderFulfillmentService orderFulfillmentService;
    private final OrderExpirationEventPublisher orderExpirationEventPublisher;
    private final Duration paymentTimeout;
    private final ObjectMapper objectMapper;

    public OrderService(
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            AfterSaleMapper afterSaleMapper,
            AfterSaleItemMapper afterSaleItemMapper,
            OrderPersistenceService orderPersistenceService,
            ProductClient productClient,
            CartService cartService,
            UserClient userClient,
            InventoryClient inventoryClient,
            RemoteCallExecutor remoteCallExecutor,
            OrderCancellationService orderCancellationService,
            OrderFulfillmentService orderFulfillmentService,
            OrderExpirationEventPublisher orderExpirationEventPublisher,
            @Value("${order.payment-timeout:PT15M}") Duration paymentTimeout,
            ObjectMapper objectMapper
    ) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.orderPersistenceService = orderPersistenceService;
        this.productClient = productClient;
        this.cartService = cartService;
        this.userClient = userClient;
        this.inventoryClient = inventoryClient;
        this.remoteCallExecutor = remoteCallExecutor;
        this.orderCancellationService = orderCancellationService;
        this.orderFulfillmentService = orderFulfillmentService;
        this.orderExpirationEventPublisher = orderExpirationEventPublisher;
        this.paymentTimeout = paymentTimeout;
        this.objectMapper = objectMapper;
    }

    public OrderResponse create(Long memberId, CreateOrderRequest request) {
        OrderEntity existing = findByRequestNo(memberId, request.requestNo().trim());
        if (existing != null) {
            clearOrderedItems(existing);
            return detail(memberId, existing.getId());
        }
        AddressDTO address = remoteCallExecutor.call(
                () -> userClient.getAddress(memberId, request.addressId()), "用户服务"
        );
        List<CartItemResponse> cartItems = cartService.getSelectedForOrder(memberId);
        if (cartItems.isEmpty()) {
            throw new BusinessException("CART_EMPTY", "请先选择要结算的商品", HttpStatus.BAD_REQUEST);
        }

        OrderEntity order = newOrder(memberId, request, address);
        List<OrderItemEntity> items = new ArrayList<>();
        BigDecimal totalAmount = BigDecimal.ZERO;
        int totalQuantity = 0;
        for (CartItemResponse cartItem : cartItems) {
            SkuDTO sku = remoteCallExecutor.call(() -> productClient.getSku(cartItem.skuId()), "商品服务");
            if (!"ON_SHELF".equals(sku.spuStatus()) || !"ENABLED".equals(sku.status())) {
                throw new BusinessException("SKU_UNAVAILABLE", "商品“" + sku.skuName() + "”当前不可购买", HttpStatus.CONFLICT);
            }
            OrderItemEntity item = newOrderItem(order.getId(), cartItem, sku);
            items.add(item);
            totalAmount = totalAmount.add(item.getLineTotal());
            totalQuantity += item.getQuantity();
        }
        order.setTotalAmount(totalAmount);
        order.setTotalQuantity(totalQuantity);

        try {
            for (OrderItemEntity item : items) {
                remoteCallExecutor.run(
                        () -> inventoryClient.reserve(new InventoryReserveRequest(
                                memberId, order.getOrderNo(), item.getSkuId(), item.getQuantity()
                        )),
                        "库存服务"
                );
            }
            orderPersistenceService.save(
                    order,
                    items,
                    cartItems.stream().map(CartItemResponse::id).toList()
            );
        } catch (RuntimeException exception) {
            releaseAfterFailure(order.getOrderNo(), exception);
            OrderEntity submitted = findByRequestNo(memberId, order.getRequestNo());
            if (submitted != null) {
                clearOrderedItems(submitted);
                return detail(memberId, submitted.getId());
            }
            throw exception;
        }
        orderExpirationEventPublisher.publish(order);
        return detail(memberId, order.getId());
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> list(Long memberId, long pageNum, long pageSize, OrderStatus status) {
        PageWindow.validate(pageNum, pageSize, PageWindow.PUBLIC_MAX_RESULTS);
        Page<OrderEntity> page = orderMapper.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.lambdaQuery(OrderEntity.class)
                        .eq(OrderEntity::getMemberId, memberId)
                        .eq(status != null, OrderEntity::getStatus, status)
                        .orderByDesc(OrderEntity::getCreatedAt)
                        .orderByDesc(OrderEntity::getId)
        );
        return new PageResponse<>(
                toResponses(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize(), page.getPages()
        );
    }

    @Transactional(readOnly = true)
    public CursorPageResponse<OrderResponse> listAfter(
            Long memberId,
            long pageSize,
            OrderStatus status,
            String encodedCursor
    ) {
        PageWindow.validate(1, pageSize, PageWindow.PUBLIC_MAX_RESULTS);
        String context = SortCursor.context(String.valueOf(memberId), String.valueOf(status));
        SortCursor cursor = SortCursor.decode(encodedCursor, context);
        LocalDateTime cursorTime = null;
        if (cursor != null) {
            try {
                cursorTime = LocalDateTime.parse(cursor.sortValue());
            } catch (DateTimeParseException exception) {
                throw SortCursor.invalid();
            }
        }
        LocalDateTime finalCursorTime = cursorTime;
        List<OrderEntity> orders = orderMapper.selectList(
                Wrappers.lambdaQuery(OrderEntity.class)
                        .eq(OrderEntity::getMemberId, memberId)
                        .eq(status != null, OrderEntity::getStatus, status)
                        .and(cursor != null, wrapper -> wrapper
                                .lt(OrderEntity::getCreatedAt, finalCursorTime)
                                .or(or -> or
                                        .eq(OrderEntity::getCreatedAt, finalCursorTime)
                                        .lt(OrderEntity::getId, cursor.id())))
                        .orderByDesc(OrderEntity::getCreatedAt)
                        .orderByDesc(OrderEntity::getId)
                        .last("LIMIT " + (pageSize + 1))
        );
        boolean hasMore = orders.size() > pageSize;
        List<OrderEntity> pageOrders = hasMore ? orders.subList(0, (int) pageSize) : orders;
        String nextCursor = hasMore && !pageOrders.isEmpty()
                ? new SortCursor(context, pageOrders.getLast().getCreatedAt().toString(), pageOrders.getLast().getId()).encode()
                : null;
        return new CursorPageResponse<>(toResponses(pageOrders), nextCursor, hasMore);
    }

    private List<OrderResponse> toResponses(List<OrderEntity> orders) {
        Map<Long, List<OrderItemEntity>> itemsByOrder = orders.isEmpty()
                ? Map.of()
                : orderItemMapper.selectList(
                        Wrappers.lambdaQuery(OrderItemEntity.class)
                                .in(OrderItemEntity::getOrderId, orders.stream().map(OrderEntity::getId).toList())
                                .orderByAsc(OrderItemEntity::getId)
                ).stream()
                        .collect(Collectors.groupingBy(OrderItemEntity::getOrderId));
        return orders.stream()
                .map(order -> toResponse(order, itemsByOrder.getOrDefault(order.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse detail(Long memberId, Long orderId) {
        OrderEntity order = getOwnedOrder(memberId, orderId);
        return toResponse(order, getOrderItems(orderId));
    }

    public OrderResponse cancel(Long memberId, Long orderId) {
        orderCancellationService.cancel(memberId, orderId);
        return detail(memberId, orderId);
    }

    public OrderResponse ship(Long orderId) {
        orderFulfillmentService.ship(orderId);
        return detailById(orderId);
    }

    public OrderResponse confirmReceipt(Long memberId, Long orderId) {
        orderFulfillmentService.confirmReceipt(memberId, orderId);
        return detail(memberId, orderId);
    }

    public OrderResponse detailById(Long orderId) {
        OrderEntity order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "订单不存在", HttpStatus.NOT_FOUND);
        }
        return toResponse(order, getOrderItems(orderId));
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listForAdmin(
            long pageNum,
            long pageSize,
            OrderStatus status,
            String orderNo
    ) {
        PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        String normalizedOrderNo = orderNo == null ? null : orderNo.trim();
        Page<OrderEntity> page = orderMapper.selectPage(
                new Page<>(pageNum, pageSize),
                Wrappers.lambdaQuery(OrderEntity.class)
                        .eq(status != null, OrderEntity::getStatus, status)
                        .like(normalizedOrderNo != null && !normalizedOrderNo.isBlank(), OrderEntity::getOrderNo, normalizedOrderNo)
                        .orderByDesc(OrderEntity::getCreatedAt)
                        .orderByDesc(OrderEntity::getId)
        );
        return new PageResponse<>(
                toResponses(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize(), page.getPages()
        );
    }

    private OrderEntity newOrder(
            Long memberId,
            CreateOrderRequest request,
            AddressDTO address
    ) {
        OrderEntity order = new OrderEntity();
        order.setId(IdWorker.getId());
        order.setOrderNo("ORD" + order.getId());
        order.setMemberId(memberId);
        order.setRequestNo(request.requestNo().trim());
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setExpiresAt(LocalDateTime.now().plus(paymentTimeout));
        order.setReceiverName(address.receiverName());
        order.setReceiverPhone(address.receiverPhone());
        order.setProvince(address.province());
        order.setCity(address.city());
        order.setDistrict(address.district());
        order.setDetail(address.detail());
        order.setCreatedBy(memberId);
        order.setUpdatedBy(memberId);
        order.setVersion(0);
        order.setDeleted(0);
        return order;
    }

    private OrderItemEntity newOrderItem(Long orderId, CartItemResponse cartItem, SkuDTO sku) {
        OrderItemEntity item = new OrderItemEntity();
        item.setId(IdWorker.getId());
        item.setOrderId(orderId);
        item.setCartItemId(cartItem.id());
        item.setSkuId(sku.id());
        item.setSpuId(sku.spuId());
        item.setSkuNo(sku.skuNo());
        item.setSkuName(sku.skuName());
        try {
            item.setSpecsJson(objectMapper.writeValueAsString(sku.specs()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法保存SKU规格", exception);
        }
        item.setImageUrl(sku.imageUrl());
        item.setUnitPrice(sku.price());
        item.setQuantity(cartItem.quantity());
        item.setLineTotal(sku.price().multiply(BigDecimal.valueOf(cartItem.quantity())));
        return item;
    }

    private void clearOrderedItems(OrderEntity order) {
        List<Long> cartItemIds = getOrderItems(order.getId()).stream()
                .map(OrderItemEntity::getCartItemId)
                .toList();
        if (cartItemIds.isEmpty()) {
            return;
        }
        try {
            cartService.removeOrderedItems(order.getMemberId(), cartItemIds);
        } catch (RuntimeException exception) {
            log.warn("订单 {} 已保存，购物车选中项暂未清理", order.getOrderNo(), exception);
        }
    }

    private void releaseAfterFailure(String orderNo, RuntimeException originalException) {
        try {
            remoteCallExecutor.run(() -> inventoryClient.release(orderNo), "库存服务");
        } catch (RuntimeException releaseException) {
            originalException.addSuppressed(releaseException);
            log.error("订单 {} 创建失败，库存释放需要重试", orderNo, releaseException);
        }
    }

    private OrderEntity findByRequestNo(Long memberId, String requestNo) {
        return orderMapper.selectOne(
                Wrappers.lambdaQuery(OrderEntity.class)
                        .eq(OrderEntity::getMemberId, memberId)
                        .eq(OrderEntity::getRequestNo, requestNo)
        );
    }

    private OrderEntity getOwnedOrder(Long memberId, Long orderId) {
        OrderEntity order = orderMapper.selectOne(
                Wrappers.lambdaQuery(OrderEntity.class)
                        .eq(OrderEntity::getId, orderId)
                        .eq(OrderEntity::getMemberId, memberId)
        );
        if (order == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "订单不存在", HttpStatus.NOT_FOUND);
        }
        return order;
    }

    private List<OrderItemEntity> getOrderItems(Long orderId) {
        return orderItemMapper.selectList(
                Wrappers.lambdaQuery(OrderItemEntity.class)
                        .eq(OrderItemEntity::getOrderId, orderId)
                        .orderByAsc(OrderItemEntity::getId)
        );
    }

    private OrderResponse toResponse(OrderEntity order, List<OrderItemEntity> items) {
        Map<Long, Integer> committedByItem = afterSaleItemMapper.selectCommittedByOrderId(order.getId()).stream()
                .collect(Collectors.toMap(AfterSaleItemQuantity::orderItemId, AfterSaleItemQuantity::quantity));
        Map<Long, Integer> refundedByItem = afterSaleItemMapper.selectRefundedByOrderId(order.getId()).stream()
                .collect(Collectors.toMap(AfterSaleItemQuantity::orderItemId, AfterSaleItemQuantity::quantity));
        List<OrderItemResponse> itemResponses = items.stream()
                .map(item -> OrderItemResponse.fromEntity(
                        item,
                        readSpecs(item.getSpecsJson()),
                        refundedByItem.getOrDefault(item.getId(), 0),
                        Math.max(item.getQuantity() - committedByItem.getOrDefault(item.getId(), 0), 0)
                ))
                .toList();
        int refundedQuantity = refundedByItem.values().stream().mapToInt(Integer::intValue).sum();
        String afterSaleStatus = resolveAfterSaleStatus(order, refundedQuantity);
        return new OrderResponse(
                order.getId(),
                order.getOrderNo(),
                order.getStatus(),
                order.getTotalQuantity(),
                order.getTotalAmount(),
                order.getReceiverName(),
                order.getReceiverPhone(),
                order.getProvince() + order.getCity() + order.getDistrict() + order.getDetail(),
                order.getCreatedAt(),
                order.getCancelledAt(),
                order.getPaidAt(),
                order.getCarrier(),
                order.getTrackingNo(),
                order.getShippedAt(),
                order.getReceivedAt(),
                afterSaleStatus,
                refundedQuantity,
                afterSaleMapper.sumRefundedAmount(order.getId()),
                order.getExpiresAt(),
                order.getVersion(),
                itemResponses
        );
    }

    private String resolveAfterSaleStatus(OrderEntity order, int refundedQuantity) {
        boolean pending = afterSaleMapper.exists(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getOrderId, order.getId())
                        .in(AfterSaleEntity::getStatus,
                                AfterSaleStatus.PENDING,
                                AfterSaleStatus.APPROVED)
        );
        if (pending) {
            return "PENDING";
        }
        if (refundedQuantity >= order.getTotalQuantity()) {
            return "REFUNDED";
        }
        if (refundedQuantity > 0) {
            return "PARTIAL_REFUNDED";
        }
        boolean hasAfterSale = afterSaleMapper.exists(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getOrderId, order.getId())
        );
        return hasAfterSale ? "REJECTED" : "NONE";
    }

    private List<SkuSpecDTO> readSpecs(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("订单SKU规格格式错误", exception);
        }
    }
}
