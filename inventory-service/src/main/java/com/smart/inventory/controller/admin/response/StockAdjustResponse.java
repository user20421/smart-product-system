package com.smart.inventory.controller.admin.response;

import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;

public record StockAdjustResponse(
        String flowNo,
        String requestNo,
        Long warehouseId,
        Long skuId,
        InventoryOperationType operationType,
        Long changeQty,
        Long beforeQty,
        Long afterQty,
        Long availableQty,
        Long lockedQty,
        Integer version
) {

    public static StockAdjustResponse from(InventoryFlowEntity flow, InventoryStockEntity stock) {
        return new StockAdjustResponse(
                flow.getFlowNo(),
                flow.getRequestNo(),
                flow.getWarehouseId(),
                flow.getSkuId(),
                flow.getOperationType(),
                flow.getChangeQty(),
                flow.getBeforeQty(),
                flow.getAfterQty(),
                stock.getAvailableQty(),
                stock.getLockedQty(),
                stock.getVersion()
        );
    }
}
