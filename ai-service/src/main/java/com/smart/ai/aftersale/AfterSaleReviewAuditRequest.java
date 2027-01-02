package com.smart.ai.aftersale;

import java.util.Map;

public record AfterSaleReviewAuditRequest(
        String reviewId,
        Long afterSaleId,
        Integer afterSaleVersion,
        String mode,
        String status,
        String decision,
        String summary,
        Map<String, Object> analysis,
        Map<String, Object> critic,
        Map<String, Object> rules,
        Map<String, Object> result,
        String message
) {
}
