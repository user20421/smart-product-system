package com.smart.ai.aftersale;

public record AfterSaleAutoStatusResponse(
        String mode,
        boolean schedulerEnabled,
        boolean running,
        long dailyUsed,
        long dailyLimit,
        long pendingCount,
        long totalToday,
        long succeededToday,
        long manualToday,
        long failedToday,
        long modelCalls,
        long failedModelCalls,
        boolean modelUsageAvailable,
        long inputTokens,
        long outputTokens
) {
}
