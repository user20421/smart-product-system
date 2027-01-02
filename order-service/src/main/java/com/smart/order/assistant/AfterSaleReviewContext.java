package com.smart.order.assistant;

import java.math.BigDecimal;
import java.util.List;

public record AfterSaleReviewContext(
        Long afterSaleId,
        String afterSaleNo,
        Long orderId,
        String orderNo,
        Long memberId,
        Integer afterSaleVersion,
        String afterSaleStatus,
        String reason,
        Integer totalQuantity,
        BigDecimal refundAmount,
        String createdAt,
        String receivedAt,
        long ageHours,
        String orderStatus,
        BigDecimal orderTotalAmount,
        String paymentStatus,
        BigDecimal paymentAmount,
        long memberPreviousCount,
        long memberRejectedCount,
        long overlappingPendingCount,
        List<AfterSaleReviewItem> items,
        String policyRecommendation,
        String rejectReason,
        List<String> ruleCodes,
        AssistantMode mode,
        BigDecimal autoApproveMaxAmount,
        Integer afterSaleMaxAgeDays,
        Boolean autoRejectEnabled
) {
}
