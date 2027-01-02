package com.smart.order.assistant;

public record AfterSaleAutomaticStatisticsResponse(
        String mode,
        long pendingCount,
        long totalToday,
        long succeededToday,
        long manualToday,
        long failedToday
) {
}
