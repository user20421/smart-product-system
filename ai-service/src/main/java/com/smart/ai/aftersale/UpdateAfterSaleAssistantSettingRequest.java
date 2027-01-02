package com.smart.ai.aftersale;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record UpdateAfterSaleAssistantSettingRequest(
        @NotNull @Pattern(regexp = "PREVIEW|SINGLE_AUTO|ALL_AUTO|DISABLED") String mode,
        @NotNull @DecimalMin("0.00") BigDecimal autoApproveMaxAmount,
        @NotNull @Min(1) @Max(30) Integer afterSaleMaxAgeDays,
        @NotNull Boolean autoRejectEnabled,
        @NotNull Integer version
) {
}
