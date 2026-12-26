package com.smart.inventory.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.inventory.controller.admin.response.WarehouseResponse;
import com.smart.inventory.domain.enums.WarehouseStatus;
import com.smart.inventory.infrastructure.mapper.WarehouseMapper;
import com.smart.inventory.infrastructure.po.WarehouseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class WarehouseService {

    private final WarehouseMapper warehouseMapper;

    public WarehouseService(WarehouseMapper warehouseMapper) {
        this.warehouseMapper = warehouseMapper;
    }

    @Transactional(readOnly = true)
    public List<WarehouseResponse> getEnabledWarehouses() {
        return warehouseMapper.selectList(
                        Wrappers.lambdaQuery(WarehouseEntity.class)
                                .eq(WarehouseEntity::getStatus, WarehouseStatus.ENABLED)
                                .orderByAsc(WarehouseEntity::getCode)
                ).stream()
                .map(WarehouseResponse::fromEntity)
                .toList();
    }
}
