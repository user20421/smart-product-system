package com.smart.ai.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDTO(
        Long id,
        String orderNo,
        String status,
        Integer totalQuantity,
        BigDecimal totalAmount,
        LocalDateTime createdAt,
        String carrier,
        String trackingNo,
        LocalDateTime shippedAt,
        String afterSaleStatus,
        List<OrderItemDTO> items
) {
}
