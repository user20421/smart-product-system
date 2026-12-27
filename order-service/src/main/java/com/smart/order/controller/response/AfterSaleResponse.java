package com.smart.order.controller.response;

import com.smart.order.domain.enums.AfterSaleStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record AfterSaleResponse(
        Long id,
        String afterSaleNo,
        Long orderId,
        String orderNo,
        AfterSaleStatus status,
        String reason,
        Integer totalQuantity,
        BigDecimal refundAmount,
        LocalDateTime createdAt,
        LocalDateTime reviewedAt,
        LocalDateTime completedAt,
        List<AfterSaleItemResponse> items
) {
}
