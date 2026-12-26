package com.smart.order.service;

import com.smart.cart.service.CartService;
import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderItemMapper;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.OrderItemEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class OrderPersistenceService {

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final CartService cartService;

    public OrderPersistenceService(
            OrderMapper orderMapper,
            OrderItemMapper orderItemMapper,
            CartService cartService
    ) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.cartService = cartService;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(OrderEntity order, List<OrderItemEntity> items, List<Long> cartItemIds) {
        orderMapper.insert(order);
        for (OrderItemEntity item : items) {
            orderItemMapper.insert(item);
        }
        cartService.removeOrderedItems(order.getMemberId(), cartItemIds);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markPaying(OrderEntity order) {
        order.setStatus(OrderStatus.PAYING);
        updateState(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void markCancelling(OrderEntity order) {
        order.setStatus(OrderStatus.CANCELLING);
        updateState(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void completeCancellation(OrderEntity order) {
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(LocalDateTime.now());
        updateState(order);
    }

    private void updateState(OrderEntity order) {
        if (orderMapper.updateById(order) == 0) {
            throw new BusinessException("ORDER_VERSION_CONFLICT", "订单已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }
    }
}
