package com.smart.order.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record AfterSaleReviewExecutionRequest(
        @NotBlank String reviewId,
        @NotNull Long afterSaleId,
        @NotNull Integer expectedVersion,
        @NotBlank @Pattern(regexp = "APPROVE|REJECT") String decision,
        boolean automatic
) {
}
