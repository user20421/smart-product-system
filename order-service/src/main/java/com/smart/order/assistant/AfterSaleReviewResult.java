package com.smart.order.assistant;

import java.math.BigDecimal;

public record AfterSaleReviewResult(
        Long afterSaleId,
        String afterSaleNo,
        String status,
        Integer version,
        BigDecimal refundAmount,
        String refundStatus,
        String refundNo,
        String completedAt
) {
}
