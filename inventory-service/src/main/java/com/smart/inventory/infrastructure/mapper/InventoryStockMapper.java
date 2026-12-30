package com.smart.inventory.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.inventory.infrastructure.po.InventoryStockEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface InventoryStockMapper extends BaseMapper<InventoryStockEntity> {

    @Select("""
            SELECT * FROM inventory_stock
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND deleted = 0
            FOR UPDATE
            """)
    InventoryStockEntity lockByWarehouseAndSku(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId
    );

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

    @Select("""
            SELECT s.*
            FROM inventory_stock s
            JOIN warehouse w ON w.id = s.warehouse_id AND w.deleted = 0 AND w.status = 'ENABLED'
            WHERE s.sku_id = #{skuId}
              AND s.available_qty >= #{quantity}
              AND s.deleted = 0
            ORDER BY s.available_qty DESC, s.warehouse_id
            LIMIT 1
            """)
    InventoryStockEntity findReservableStock(@Param("skuId") Long skuId, @Param("quantity") Integer quantity);

    @Update("""
            UPDATE inventory_stock
            SET available_qty = available_qty - #{quantity},
                locked_qty = locked_qty + #{quantity},
                version = version + 1,
                updated_at = NOW(6),
                updated_by = #{memberId}
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND available_qty >= #{quantity}
              AND deleted = 0
            """)
    int reserveStock(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("quantity") Integer quantity,
            @Param("memberId") Long memberId
    );

    @Update("""
            UPDATE inventory_stock
            SET available_qty = available_qty + #{quantity},
                locked_qty = locked_qty - #{quantity},
                version = version + 1,
                updated_at = NOW(6),
                updated_by = #{memberId}
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND locked_qty >= #{quantity}
              AND deleted = 0
            """)
    int releaseStock(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("quantity") Long quantity,
            @Param("memberId") Long memberId
    );

    @Update("""
            UPDATE inventory_stock
            SET locked_qty = locked_qty - #{quantity},
                version = version + 1,
                updated_at = NOW(6),
                updated_by = #{memberId}
            WHERE warehouse_id = #{warehouseId}
              AND sku_id = #{skuId}
              AND locked_qty >= #{quantity}
              AND deleted = 0
            """)
    int deductLockedStock(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("quantity") Long quantity,
            @Param("memberId") Long memberId
    );

    List<InventoryStockEntity> selectStockPage(
            @Param("warehouseId") Long warehouseId,
            @Param("skuId") Long skuId,
            @Param("offset") long offset,
            @Param("limit") long limit
    );

    long countStockPage(@Param("warehouseId") Long warehouseId, @Param("skuId") Long skuId);
}
