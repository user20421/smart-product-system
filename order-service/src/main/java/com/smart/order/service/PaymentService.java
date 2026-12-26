package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.client.InventoryClient;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.mapper.PaymentRecordMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.PaymentRecordEntity;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class PaymentService {

    private final OrderMapper orderMapper;
    private final PaymentRecordMapper paymentRecordMapper;
    private final OrderPersistenceService orderPersistenceService;
    private final PaymentPersistenceService paymentPersistenceService;
    private final OrderCancellationService orderCancellationService;
    private final OrderService orderService;
    private final InventoryClient inventoryClient;
    private final RemoteCallExecutor remoteCallExecutor;

    public PaymentService(
            OrderMapper orderMapper,
            PaymentRecordMapper paymentRecordMapper,
            OrderPersistenceService orderPersistenceService,
            PaymentPersistenceService paymentPersistenceService,
            OrderCancellationService orderCancellationService,
            OrderService orderService,
            InventoryClient inventoryClient,
            RemoteCallExecutor remoteCallExecutor
    ) {
        this.orderMapper = orderMapper;
        this.paymentRecordMapper = paymentRecordMapper;
        this.orderPersistenceService = orderPersistenceService;
        this.paymentPersistenceService = paymentPersistenceService;
        this.orderCancellationService = orderCancellationService;
        this.orderService = orderService;
        this.inventoryClient = inventoryClient;
        this.remoteCallExecutor = remoteCallExecutor;
    }

    public OrderResponse pay(Long memberId, Long orderId, PayOrderRequest request) {
        OrderEntity order = getOwnedOrder(memberId, orderId);
        if (order.getStatus() == OrderStatus.PAID) {
            return orderService.detail(memberId, orderId);
        }
        String requestNo = request.requestNo().trim();
        PaymentRecordEntity sameRequest = paymentRecordMapper.selectOne(
                Wrappers.lambdaQuery(PaymentRecordEntity.class)
                        .eq(PaymentRecordEntity::getMemberId, memberId)
                        .eq(PaymentRecordEntity::getRequestNo, requestNo)
        );
        if (sameRequest != null) {
            if (!sameRequest.getOrderId().equals(orderId)) {
                throw new BusinessException("PAYMENT_REQUEST_CONFLICT", "支付请求编号已用于其他订单", HttpStatus.CONFLICT);
            }
            return orderService.detail(memberId, orderId);
        }
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            if (!order.getExpiresAt().isAfter(LocalDateTime.now())) {
                orderCancellationService.cancelExpired(orderId);
                throw new BusinessException("ORDER_EXPIRED", "订单已超时取消，请重新下单", HttpStatus.CONFLICT);
            }
            orderPersistenceService.markPaying(order);
        } else if (order.getStatus() != OrderStatus.PAYING) {
            throw new BusinessException("ORDER_NOT_PAYABLE", "当前订单状态不允许支付", HttpStatus.CONFLICT);
        }

        OrderEntity payingOrder = getOwnedOrder(memberId, orderId);
        if (payingOrder.getStatus() != OrderStatus.PAYING) {
            throw new BusinessException("ORDER_NOT_PAYABLE", "订单状态已变化，请刷新后重试", HttpStatus.CONFLICT);
        }
        remoteCallExecutor.run(() -> inventoryClient.deduct(payingOrder.getOrderNo()), "库存服务");
        try {
            paymentPersistenceService.completePayment(payingOrder, requestNo);
        } catch (DuplicateKeyException exception) {
            PaymentRecordEntity existing = paymentRecordMapper.selectOne(
                    Wrappers.lambdaQuery(PaymentRecordEntity.class).eq(PaymentRecordEntity::getOrderId, orderId)
            );
            if (existing == null) {
                throw exception;
            }
        }
        return orderService.detail(memberId, orderId);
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
}
