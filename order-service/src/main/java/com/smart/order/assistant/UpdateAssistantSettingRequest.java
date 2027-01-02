package com.smart.order.assistant;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateAssistantSettingRequest(
        @NotNull AssistantMode mode,
        @NotNull @DecimalMin(value = "0.00") BigDecimal autoApproveMaxAmount,
        @NotNull @Min(1) @Max(30) Integer afterSaleMaxAgeDays,
        @NotNull Boolean autoRejectEnabled,
        @NotNull Integer version
) {
}
