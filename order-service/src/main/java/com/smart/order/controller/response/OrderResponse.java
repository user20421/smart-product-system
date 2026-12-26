package com.smart.order.controller.response;

import com.smart.order.domain.enums.OrderStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNo,
        OrderStatus status,
        Integer totalQuantity,
        BigDecimal totalAmount,
        String receiverName,
        String receiverPhone,
        String fullAddress,
        LocalDateTime createdAt,
        LocalDateTime cancelledAt,
        LocalDateTime paidAt,
        LocalDateTime expiresAt,
        Integer version,
        List<OrderItemResponse> items
) {
}
