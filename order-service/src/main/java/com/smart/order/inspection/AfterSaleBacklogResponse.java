package com.smart.order.inspection;

import java.util.List;

public record AfterSaleBacklogResponse(
        int staleHours,
        long pendingCount,
        long staleCount,
        long oldestPendingHours,
        List<AfterSaleBacklogItem> records
) {
}
