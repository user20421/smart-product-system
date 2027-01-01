package com.smart.inventory.inspection;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class InventoryRiskItem {

    private Long skuId;
    private Long warehouseId;
    private Long availableQty;
    private Long outflowQty;
    private BigDecimal dailyOutflow;
    private BigDecimal coverageDays;
    private Long recommendedQty;
}
