package com.smart.order.assistant;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record AssistantSettingResponse(
        Long id,
        AssistantMode mode,
        BigDecimal autoApproveMaxAmount,
        Integer afterSaleMaxAgeDays,
        Boolean autoRejectEnabled,
        Integer version,
        LocalDateTime updatedAt
) {
}
