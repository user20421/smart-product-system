package com.smart.order.inspection;

import java.time.LocalDateTime;

public record AfterSaleBacklogItem(
        Long id,
        String afterSaleNo,
        String orderNo,
        long waitingHours,
        LocalDateTime createdAt
) {
}
