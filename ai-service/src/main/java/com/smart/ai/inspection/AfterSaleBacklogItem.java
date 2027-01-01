package com.smart.ai.inspection;

import java.time.LocalDateTime;

public record AfterSaleBacklogItem(
        Long id,
        String afterSaleNo,
        String orderNo,
        long waitingHours,
        LocalDateTime createdAt
) {
}
