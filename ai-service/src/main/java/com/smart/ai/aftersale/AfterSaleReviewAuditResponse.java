package com.smart.ai.aftersale;

import java.time.LocalDateTime;

public record AfterSaleReviewAuditResponse(
        Long auditId,
        String reviewId,
        Long afterSaleId,
        String status,
        String decision,
        String summary,
        String message,
        LocalDateTime createdAt
) {
}
