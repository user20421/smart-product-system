package com.smart.ai.inspection;

import java.math.BigDecimal;

public record InventoryRiskItem(
        Long skuId,
        Long warehouseId,
        Long availableQty,
        Long outflowQty,
        BigDecimal dailyOutflow,
        BigDecimal coverageDays,
        Long recommendedQty
) {
}
