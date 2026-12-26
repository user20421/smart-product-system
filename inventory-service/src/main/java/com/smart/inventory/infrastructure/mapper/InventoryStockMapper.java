package com.smart.inventory.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

public interface InventoryStockMapper extends BaseMapper<InventoryStockEntity> {

    @Update("""
            UPDATE inventory_stock
            SET available_qty = available_qty + #{quantity},
                version = version + 1,
                updated_at = NOW(6),
                updated_by = #{operatorId}
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND deleted = 0
            """)
    int increaseAvailable(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("quantity") Long quantity,
            @Param("operatorId") Long operatorId
    );

    @Update("""
            UPDATE inventory_stock
            SET available_qty = available_qty - #{quantity},
                version = version + 1,
                updated_at = NOW(6),
                updated_by = #{operatorId}
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND available_qty >= #{quantity}
              AND deleted = 0
            """)
    int decreaseAvailable(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("quantity") Long quantity,
            @Param("operatorId") Long operatorId
    );
}
