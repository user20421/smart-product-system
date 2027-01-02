package com.smart.ai.aftersale;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AfterSaleAssistantSettingResponse(
        Long id,
        String mode,
        BigDecimal autoApproveMaxAmount,
        Integer afterSaleMaxAgeDays,
        Boolean autoRejectEnabled,
        Integer version,
        LocalDateTime updatedAt
) {
}
