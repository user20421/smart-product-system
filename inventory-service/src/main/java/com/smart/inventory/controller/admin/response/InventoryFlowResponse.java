package com.smart.inventory.controller.admin.response;

import com.smart.inventory.domain.enums.InventoryOperationType;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;

import java.time.LocalDateTime;

public record InventoryFlowResponse(
        Long id,
        String flowNo,
        String requestNo,
        Long warehouseId,
        Long skuId,
        String bizType,
        InventoryOperationType operationType,
        Long changeQty,
        Long beforeQty,
        Long afterQty,
        Long operatorId,
        String remark,
        LocalDateTime createdAt
) {

    public static InventoryFlowResponse fromEntity(InventoryFlowEntity entity) {
        return new InventoryFlowResponse(
                entity.getId(),
                entity.getFlowNo(),
                entity.getRequestNo(),
                entity.getWarehouseId(),
                entity.getSkuId(),
                entity.getBizType(),
                entity.getOperationType(),
                entity.getChangeQty(),
                entity.getBeforeQty(),
                entity.getAfterQty(),
                entity.getOperatorId(),
                entity.getRemark(),
                entity.getCreatedAt()
        );
    }
}
