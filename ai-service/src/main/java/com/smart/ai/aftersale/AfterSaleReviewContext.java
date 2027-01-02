package com.smart.ai.aftersale;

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
        List<Item> items,
        String policyRecommendation,
        String rejectReason,
        List<String> ruleCodes,
        String mode,
        BigDecimal autoApproveMaxAmount,
        Integer afterSaleMaxAgeDays,
        Boolean autoRejectEnabled
) {
    public record Item(
            Long orderItemId,
            Long skuId,
            String skuName,
            Integer requestedQuantity,
            Integer orderedQuantity,
            Integer otherCommittedQuantity,
            Integer remainingQuantity,
            BigDecimal unitPrice,
            BigDecimal refundAmount
    ) {
    }
}
