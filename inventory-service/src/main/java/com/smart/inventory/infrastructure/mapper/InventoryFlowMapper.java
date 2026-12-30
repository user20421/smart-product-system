package com.smart.inventory.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.inventory.infrastructure.po.InventoryFlowEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface InventoryFlowMapper extends BaseMapper<InventoryFlowEntity> {

    List<InventoryFlowEntity> selectFlowPage(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("offset") long offset,
            @Param("limit") long limit
    );

    long countFlowPage(@Param("warehouseId") Long warehouseId, @Param("skuId") Long skuId);
}
