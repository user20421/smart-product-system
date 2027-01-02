package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.api.PageResponse;
import com.smart.common.api.PageWindow;
import com.smart.common.exception.BusinessException;
import com.smart.inventory.api.InventoryClient;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.smart.order.controller.request.AfterSaleCreateRequest;
import com.smart.order.controller.response.AfterSaleItemResponse;
import com.smart.order.controller.response.AfterSaleResponse;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.AfterSaleItemMapper;
import com.smart.order.infrastructure.mapper.AfterSaleItemQuantity;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.mapper.OrderItemMapper;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import com.smart.order.infrastructure.po.AfterSaleItemEntity;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.OrderItemEntity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AfterSaleService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final AfterSalePersistenceService afterSalePersistenceService;
    private final InventoryClient inventoryClient;
    private final RemoteCallExecutor remoteCallExecutor;

    public AfterSaleService(
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            AfterSaleMapper afterSaleMapper,
            AfterSaleItemMapper afterSaleItemMapper,
            AfterSalePersistenceService afterSalePersistenceService,
            InventoryClient inventoryClient,
            RemoteCallExecutor remoteCallExecutor
    ) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.afterSalePersistenceService = afterSalePersistenceService;
        this.inventoryClient = inventoryClient;
        this.remoteCallExecutor = remoteCallExecutor;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public AfterSaleResponse apply(Long memberId, Long orderId, AfterSaleCreateRequest request) {
        String requestNo = request.requestNo().trim();
        AfterSaleEntity existing = afterSaleMapper.selectOne(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getMemberId, memberId)
                        .eq(AfterSaleEntity::getRequestNo, requestNo)
        );
        if (existing != null) {
            if (!existing.getOrderId().equals(orderId)) {
                throw new BusinessException("AFTER_SALE_REQUEST_CONFLICT", "请求号已用于其他订单", HttpStatus.CONFLICT);
            }
            return detailForMember(memberId, existing.getId());
        }
        OrderEntity order = getOwnedOrder(memberId, orderId);
        if (order.getStatus() != OrderStatus.COMPLETED) {
            throw new BusinessException("ORDER_NOT_AFTER_SAILABLE", "订单确认收货后才能申请售后", HttpStatus.CONFLICT);
        }
        if (request.items() == null || request.items().isEmpty()) {
            throw new BusinessException("AFTER_SALE_ITEMS_EMPTY", "请选择要退货的商品", HttpStatus.BAD_REQUEST);
        }
        Set<Long> uniqueIds = new HashSet<>();
        for (AfterSaleCreateRequest.Item item : request.items()) {
            if (item.orderItemId() == null || item.quantity() == null || item.quantity() <= 0) {
                throw new BusinessException("AFTER_SALE_ITEM_INVALID", "退货商品和数量不合法", HttpStatus.BAD_REQUEST);
            }
            if (!uniqueIds.add(item.orderItemId())) {
                throw new BusinessException("AFTER_SALE_ITEM_DUPLICATED", "同一商品不能重复申请", HttpStatus.BAD_REQUEST);
            }
        }
        List<AfterSaleCreateRequest.Item> requestedItems = request.items().stream()
                .sorted(Comparator.comparing(AfterSaleCreateRequest.Item::orderItemId))
                .toList();
        List<OrderItemEntity> orderItems = new ArrayList<>();
        for (AfterSaleCreateRequest.Item item : requestedItems) {
            OrderItemEntity orderItem = orderItemMapper.lockById(item.orderItemId());
            if (orderItem == null || !orderItem.getOrderId().equals(orderId)) {
                throw new BusinessException("ORDER_ITEM_NOT_FOUND", "订单明细不存在", HttpStatus.NOT_FOUND);
            }
            orderItems.add(orderItem);
        }
        Map<Long, Integer> committedByItem = afterSaleItemMapper.selectCommittedByOrderId(orderId).stream()
                .collect(Collectors.toMap(AfterSaleItemQuantity::orderItemId, AfterSaleItemQuantity::quantity));

        AfterSaleEntity afterSale = new AfterSaleEntity();
        afterSale.setId(IdWorker.getId());
        afterSale.setAfterSaleNo("AS" + afterSale.getId());
        afterSale.setOrderId(order.getId());
        afterSale.setOrderNo(order.getOrderNo());
        afterSale.setMemberId(memberId);
        afterSale.setRequestNo(requestNo);
        afterSale.setStatus(AfterSaleStatus.PENDING);
        afterSale.setReason(request.reason() == null || request.reason().isBlank() ? null : request.reason().trim());
        afterSale.setVersion(0);
        afterSale.setDeleted(0);
        afterSale.setCreatedAt(LocalDateTime.now());

        int totalQuantity = 0;
        BigDecimal refundAmount = BigDecimal.ZERO;
        List<AfterSaleItemEntity> afterSaleItems = new ArrayList<>();
        for (int index = 0; index < requestedItems.size(); index++) {
            AfterSaleCreateRequest.Item requested = requestedItems.get(index);
            OrderItemEntity orderItem = orderItems.get(index);
            int committed = committedByItem.getOrDefault(orderItem.getId(), 0);
            int available = orderItem.getQuantity() - committed;
            if (requested.quantity() > available) {
                throw new BusinessException(
                        "AFTER_SALE_QUANTITY_EXCEEDED",
                        "退货数量超过可退数量，当前最多可退" + Math.max(available, 0) + "件",
                        HttpStatus.CONFLICT
                );
            }
            BigDecimal itemRefund = orderItem.getUnitPrice().multiply(BigDecimal.valueOf(requested.quantity()));
            AfterSaleItemEntity afterSaleItem = new AfterSaleItemEntity();
            afterSaleItem.setId(IdWorker.getId());
            afterSaleItem.setAfterSaleId(afterSale.getId());
            afterSaleItem.setOrderItemId(orderItem.getId());
            afterSaleItem.setSkuId(orderItem.getSkuId());
            afterSaleItem.setQuantity(requested.quantity());
            afterSaleItem.setUnitPrice(orderItem.getUnitPrice());
            afterSaleItem.setRefundAmount(itemRefund);
            afterSaleItem.setCreatedAt(afterSale.getCreatedAt());
            afterSaleItems.add(afterSaleItem);
            totalQuantity += requested.quantity();
            refundAmount = refundAmount.add(itemRefund);
        }
        afterSale.setTotalQuantity(totalQuantity);
        afterSale.setRefundAmount(refundAmount);
        afterSalePersistenceService.create(afterSale, afterSaleItems);
        return detailForMember(memberId, afterSale.getId());
    }

    public AfterSaleResponse approveReviewed(Long afterSaleId, Integer expectedVersion) {
        assertReviewVersion(afterSaleId, expectedVersion);
        return approve(afterSaleId);
    }

    public AfterSaleResponse rejectReviewed(Long afterSaleId, Integer expectedVersion) {
        assertReviewVersion(afterSaleId, expectedVersion);
        return reject(afterSaleId);
    }

    private void assertReviewVersion(Long afterSaleId, Integer expectedVersion) {
        if (!getRequiredAfterSale(afterSaleId).getVersion().equals(expectedVersion)) {
            throw new BusinessException("AFTER_SALE_VERSION_CONFLICT", "售后申请已变化，请重新审核", HttpStatus.CONFLICT);
        }
    }

    public AfterSaleResponse approve(Long afterSaleId) {
        AfterSaleEntity afterSale = getRequiredAfterSale(afterSaleId);
        if (afterSale.getStatus() == AfterSaleStatus.COMPLETED) {
            return detailById(afterSaleId);
        }
        if (afterSale.getStatus() == AfterSaleStatus.REJECTED) {
            throw notReviewable();
        }
        if (afterSale.getStatus() == AfterSaleStatus.PENDING
                && !afterSalePersistenceService.markApproved(afterSale)) {
            afterSale = getRequiredAfterSale(afterSaleId);
            if (afterSale.getStatus() == AfterSaleStatus.COMPLETED) {
                return detailById(afterSaleId);
            }
        }
        if (afterSale.getStatus() != AfterSaleStatus.APPROVED) {
            throw notReviewable();
        }
        AfterSaleEntity approvedAfterSale = afterSale;
        List<AfterSaleItemEntity> items = getAfterSaleItems(afterSaleId);
        for (AfterSaleItemEntity item : items) {
            remoteCallExecutor.run(
                    () -> inventoryClient.restock(new InventoryRestockRequest(
                            approvedAfterSale.getMemberId(),
                            approvedAfterSale.getAfterSaleNo(),
                            approvedAfterSale.getOrderNo(),
                            item.getSkuId(),
                            item.getQuantity()
                    )),
                    "库存服务"
            );
        }
        try {
            afterSalePersistenceService.complete(afterSale);
        } catch (DuplicateKeyException exception) {
            if (getRequiredAfterSale(afterSaleId).getStatus() != AfterSaleStatus.COMPLETED) {
                throw exception;
            }
        }
        return detailById(afterSaleId);
    }

    public AfterSaleResponse reject(Long afterSaleId) {
        AfterSaleEntity afterSale = getRequiredAfterSale(afterSaleId);
        if (afterSale.getStatus() == AfterSaleStatus.REJECTED) {
            return detailById(afterSaleId);
        }
        if (afterSale.getStatus() != AfterSaleStatus.PENDING) {
            throw notReviewable();
        }
        if (!afterSalePersistenceService.markRejected(afterSale)) {
            afterSale = getRequiredAfterSale(afterSaleId);
            if (afterSale.getStatus() == AfterSaleStatus.REJECTED) {
                return detailById(afterSaleId);
            }
            throw new BusinessException("AFTER_SALE_VERSION_CONFLICT", "售后申请已被处理，请刷新后重试", HttpStatus.CONFLICT);
        }
        return detailById(afterSaleId);
    }

    public AfterSaleResponse detailForMember(Long memberId, Long afterSaleId) {
        AfterSaleEntity afterSale = getRequiredAfterSale(afterSaleId);
        if (!afterSale.getMemberId().equals(memberId)) {
            throw new BusinessException("AFTER_SALE_NOT_FOUND", "售后申请不存在", HttpStatus.NOT_FOUND);
        }
        return toResponse(afterSale);
    }

    public AfterSaleResponse detailById(Long afterSaleId) {
        return toResponse(getRequiredAfterSale(afterSaleId));
    }

    public List<AfterSaleResponse> listForMember(Long memberId, Long orderId) {
        getOwnedOrder(memberId, orderId);
        return afterSaleMapper.selectList(
                        Wrappers.lambdaQuery(AfterSaleEntity.class)
                                .eq(AfterSaleEntity::getMemberId, memberId)
                                .eq(AfterSaleEntity::getOrderId, orderId)
                                .orderByDesc(AfterSaleEntity::getCreatedAt)
                                .orderByDesc(AfterSaleEntity::getId)
                ).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<AfterSaleResponse> listForAdmin(
            long pageNum,
            long pageSize,
            AfterSaleStatus status,
            String orderNo
    ) {
        long offset = PageWindow.validate(pageNum, pageSize, PageWindow.ADMIN_MAX_RESULTS);
        String normalizedOrderNo = orderNo == null ? null : orderNo.trim();
        List<AfterSaleEntity> records = afterSaleMapper.selectAdminPage(status, normalizedOrderNo, offset, pageSize);
        long total = afterSaleMapper.countAdminPage(status, normalizedOrderNo);
        return new PageResponse<>(
                records.stream().map(this::toResponse).toList(),
                total,
                pageNum,
                pageSize,
                (total + pageSize - 1) / pageSize
        );
    }

    private AfterSaleResponse toResponse(AfterSaleEntity afterSale) {
        List<AfterSaleItemEntity> items = getAfterSaleItems(afterSale.getId());
        Map<Long, OrderItemEntity> orderItems = items.isEmpty()
                ? Map.of()
                : orderItemMapper.selectByIds(items.stream().map(AfterSaleItemEntity::getOrderItemId).toList()).stream()
                        .collect(Collectors.toMap(OrderItemEntity::getId, Function.identity()));
        List<AfterSaleItemResponse> itemResponses = items.stream()
                .map(item -> new AfterSaleItemResponse(
                        item.getOrderItemId(),
                        item.getSkuId(),
                        orderItems.get(item.getOrderItemId()).getSkuName(),
                        item.getQuantity(),
                        item.getUnitPrice(),
                        item.getRefundAmount()
                ))
                .toList();
        return new AfterSaleResponse(
                afterSale.getId(),
                afterSale.getAfterSaleNo(),
                afterSale.getOrderId(),
                afterSale.getOrderNo(),
                afterSale.getStatus(),
                afterSale.getReason(),
                afterSale.getTotalQuantity(),
                afterSale.getRefundAmount(),
                afterSale.getCreatedAt(),
                afterSale.getReviewedAt(),
                afterSale.getCompletedAt(),
                itemResponses
        );
    }

    private List<AfterSaleItemEntity> getAfterSaleItems(Long afterSaleId) {
        return afterSaleItemMapper.selectList(
                Wrappers.lambdaQuery(AfterSaleItemEntity.class)
                        .eq(AfterSaleItemEntity::getAfterSaleId, afterSaleId)
                        .orderByAsc(AfterSaleItemEntity::getId)
        );
    }

    private AfterSaleEntity getRequiredAfterSale(Long afterSaleId) {
        AfterSaleEntity afterSale = afterSaleMapper.selectById(afterSaleId);
        if (afterSale == null) {
            throw new BusinessException("AFTER_SALE_NOT_FOUND", "售后申请不存在", HttpStatus.NOT_FOUND);
        }
        return afterSale;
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

    private BusinessException notReviewable() {
        return new BusinessException("AFTER_SALE_NOT_REVIEWABLE", "当前售后状态不允许审核", HttpStatus.CONFLICT);
    }
}
