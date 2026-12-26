package com.smart.inventory.controller.admin.response;

import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.po.WarehouseEntity;

public record WarehouseResponse(Long id, String code, String name, WarehouseStatus status) {

    public static WarehouseResponse fromEntity(WarehouseEntity entity) {
        return new WarehouseResponse(entity.getId(), entity.getCode(), entity.getName(), entity.getStatus());
    }
}
