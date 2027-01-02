package com.smart.ai.aftersale;

public record AfterSaleReviewExecutionRequest(
        String reviewId,
        Long afterSaleId,
        Integer expectedVersion,
        String decision,
        boolean automatic
) {
}
