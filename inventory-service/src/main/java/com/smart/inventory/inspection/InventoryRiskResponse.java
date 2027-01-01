package com.smart.inventory.inspection;

import java.util.List;

public record InventoryRiskResponse(
        int windowDays,
        int targetCoverageDays,
        List<InventoryRiskItem> records
) {
}
