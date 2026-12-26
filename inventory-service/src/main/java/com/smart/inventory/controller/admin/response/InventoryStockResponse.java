package com.smart.inventory.controller.admin.response;

import com.smart.inventory.infrastructure.po.InventoryStockEntity;

import java.time.LocalDateTime;

public record InventoryStockResponse(
        Long id,
        Long warehouseId,
        Long skuId,
        Long availableQty,
        Long lockedQty,
        Integer version,
        LocalDateTime updatedAt
) {

    public static InventoryStockResponse fromEntity(InventoryStockEntity entity) {
        return new InventoryStockResponse(
                entity.getId(),
                entity.getWarehouseId(),
                entity.getSkuId(),
                entity.getAvailableQty(),
                entity.getLockedQty(),
                entity.getVersion(),
                entity.getUpdatedAt()
        );
    }
}
