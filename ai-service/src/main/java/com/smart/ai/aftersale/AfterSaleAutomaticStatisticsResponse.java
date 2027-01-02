package com.smart.ai.aftersale;

public record AfterSaleAutomaticStatisticsResponse(
        String mode,
        long pendingCount,
        long totalToday,
        long succeededToday,
        long manualToday,
        long failedToday
) {
}
