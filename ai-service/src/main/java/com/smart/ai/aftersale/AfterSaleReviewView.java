package com.smart.ai.aftersale;

import java.util.Map;

public record AfterSaleReviewView(
        String reviewId,
        Long afterSaleId,
        String afterSaleNo,
        String status,
        String decision,
        String mode,
        String summary,
        Map<String, Object> facts,
        Map<String, Object> analysis,
        Map<String, Object> critic,
        Map<String, Object> rules,
        int reviewRound,
        Map<String, Object> result,
        String createdAt,
        String expiresAt,
        String startedAt,
        String message,
        boolean attempted
) {
}
