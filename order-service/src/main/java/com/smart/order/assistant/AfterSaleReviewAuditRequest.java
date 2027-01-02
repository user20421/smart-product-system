package com.smart.order.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record AfterSaleReviewAuditRequest(
        @NotBlank @Size(max = 64) String reviewId,
        @NotNull Long afterSaleId,
        @NotNull Integer afterSaleVersion,
        @NotBlank String mode,
        @NotBlank String status,
        @NotBlank String decision,
        @NotBlank @Size(max = 500) String summary,
        Map<String, Object> analysis,
        Map<String, Object> critic,
        Map<String, Object> rules,
        Map<String, Object> result,
        @Size(max = 500) String message
) {
}
