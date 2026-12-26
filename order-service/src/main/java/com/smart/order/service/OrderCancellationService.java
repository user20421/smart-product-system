package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.client.InventoryClient;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class OrderCancellationService {

    private final OrderMapper orderMapper;
    private final OrderPersistenceService orderPersistenceService;
    private final InventoryClient inventoryClient;
    private final RemoteCallExecutor remoteCallExecutor;

    public OrderCancellationService(
            OrderMapper orderMapper,
            OrderPersistenceService orderPersistenceService,
            InventoryClient inventoryClient,
            RemoteCallExecutor remoteCallExecutor
    ) {
        this.orderMapper = orderMapper;
        this.orderPersistenceService = orderPersistenceService;
        this.inventoryClient = inventoryClient;
        this.remoteCallExecutor = remoteCallExecutor;
    }

    public void cancel(Long memberId, Long orderId) {
        OrderEntity order = getOrder(memberId, orderId);
        if (order.getStatus() == OrderStatus.CANCELLED) {
            return;
        }
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            orderPersistenceService.markCancelling(order);
        } else if (order.getStatus() != OrderStatus.CANCELLING) {
            throw new BusinessException("ORDER_NOT_CANCELLABLE", "当前订单状态不允许取消", HttpStatus.CONFLICT);
        }
        completeCancellation(orderId);
    }

    public void cancelExpired(Long orderId) {
        OrderEntity order = orderMapper.selectById(orderId);
        if (order == null || order.getStatus() == OrderStatus.CANCELLED) {
            return;
        }
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            if (order.getExpiresAt().isAfter(LocalDateTime.now())) {
                return;
            }
            orderPersistenceService.markCancelling(order);
        } else if (order.getStatus() != OrderStatus.CANCELLING) {
            return;
        }
        completeCancellation(orderId);
    }

    private void completeCancellation(Long orderId) {
        OrderEntity order = orderMapper.selectById(orderId);
        if (order.getStatus() != OrderStatus.CANCELLING) {
            return;
        }
        remoteCallExecutor.run(() -> inventoryClient.release(order.getOrderNo()), "库存服务");
        orderPersistenceService.completeCancellation(order);
    }

    private OrderEntity getOrder(Long memberId, Long orderId) {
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
