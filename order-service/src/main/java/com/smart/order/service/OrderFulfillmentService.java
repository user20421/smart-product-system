package com.smart.order.service;

import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class OrderFulfillmentService {

    private static final String CARRIER = "智能物流";
    private static final DateTimeFormatter TRACKING_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS");

    private final OrderMapper orderMapper;

    public OrderFulfillmentService(OrderMapper orderMapper) {
        this.orderMapper = orderMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void ship(Long orderId) {
        OrderEntity order = getRequiredOrder(orderId);
        if (order.getStatus() == OrderStatus.SHIPPED || order.getStatus() == OrderStatus.COMPLETED) {
            return;
        }
        if (order.getStatus() != OrderStatus.PAID) {
            throw new BusinessException("ORDER_NOT_SHIPPABLE", "当前订单状态不允许发货", HttpStatus.CONFLICT);
        }
        LocalDateTime now = LocalDateTime.now();
        order.setStatus(OrderStatus.SHIPPED);
        order.setCarrier(CARRIER);
        order.setTrackingNo("SP" + TRACKING_TIME.format(now) + order.getId());
        order.setShippedAt(now);
        if (orderMapper.updateById(order) == 0) {
            OrderEntity current = getRequiredOrder(orderId);
            if (current.getStatus() == OrderStatus.SHIPPED || current.getStatus() == OrderStatus.COMPLETED) {
                return;
            }
            throw conflict();
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void confirmReceipt(Long memberId, Long orderId) {
        OrderEntity order = getOwnedOrder(memberId, orderId);
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return;
        }
        if (order.getStatus() != OrderStatus.SHIPPED) {
            throw new BusinessException("ORDER_NOT_RECEIVABLE", "当前订单状态不允许确认收货", HttpStatus.CONFLICT);
        }
        order.setStatus(OrderStatus.COMPLETED);
        order.setReceivedAt(LocalDateTime.now());
        if (orderMapper.updateById(order) == 0) {
            OrderEntity current = getOwnedOrder(memberId, orderId);
            if (current.getStatus() == OrderStatus.COMPLETED) {
                return;
            }
            throw conflict();
        }
    }

    private OrderEntity getRequiredOrder(Long orderId) {
        OrderEntity order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new BusinessException("ORDER_NOT_FOUND", "订单不存在", HttpStatus.NOT_FOUND);
        }
        return order;
    }

    private OrderEntity getOwnedOrder(Long memberId, Long orderId) {
        OrderEntity order = getRequiredOrder(orderId);
        if (!order.getMemberId().equals(memberId)) {
            throw new BusinessException("ORDER_NOT_FOUND", "订单不存在", HttpStatus.NOT_FOUND);
        }
        return order;
    }

    private BusinessException conflict() {
        return new BusinessException("ORDER_VERSION_CONFLICT", "订单已被修改，请刷新后重试", HttpStatus.CONFLICT);
    }
}
