package com.smart.ai.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderSummaryDTO(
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
        String itemSummary
) {
    public static OrderSummaryDTO from(OrderDTO order) {
        List<OrderItemDTO> items = order.items() == null ? List.of() : order.items();
        String summary = items.stream()
                .limit(2)
                .map(item -> item.skuName() + " × " + item.quantity())
                .reduce((left, right) -> left + "； " + right)
                .orElse("暂无商品明细");
        if (items.size() > 2) {
            summary += " 等" + items.size() + "项商品";
        }
        return new OrderSummaryDTO(
                order.id(), order.orderNo(), order.status(), order.totalQuantity(), order.totalAmount(),
                order.createdAt(), order.carrier(), order.trackingNo(), order.shippedAt(), order.afterSaleStatus(), summary
        );
    }
}
