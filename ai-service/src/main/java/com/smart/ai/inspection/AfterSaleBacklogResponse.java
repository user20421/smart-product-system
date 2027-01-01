package com.smart.ai.inspection;

import java.util.List;

public record AfterSaleBacklogResponse(
        int staleHours,
        long pendingCount,
        long staleCount,
        long oldestPendingHours,
        List<AfterSaleBacklogItem> records
) {
}
