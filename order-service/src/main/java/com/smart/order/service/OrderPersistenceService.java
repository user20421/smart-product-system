package com.smart.order.service;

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

    public OrderPersistenceService(OrderMapper orderMapper, OrderItemMapper orderItemMapper) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(OrderEntity order, List<OrderItemEntity> items) {
        orderMapper.insert(order);
        for (OrderItemEntity item : items) {
            orderItemMapper.insert(item);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(OrderEntity order) {
        order.setStatus(OrderStatus.CANCELLED);
        order.setCancelledAt(LocalDateTime.now());
        if (orderMapper.updateById(order) == 0) {
            throw new BusinessException("ORDER_VERSION_CONFLICT", "订单已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }
    }
}
