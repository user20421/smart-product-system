package com.smart.inventory.infrastructure.mapper;

import com.smart.inventory.inspection.InventoryRiskItem;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface InventoryInspectionMapper {

    @Select("""
            SELECT
                s.sku_id AS skuId,
                s.warehouse_id AS warehouseId,
                s.available_qty AS availableQty,
                COALESCE(SUM(CASE
                    WHEN f.operation_type IN ('DEDUCT', 'OUTBOUND') THEN ABS(f.change_qty)
                    ELSE 0
                END), 0) AS outflowQty,
                ROUND(COALESCE(SUM(CASE
                    WHEN f.operation_type IN ('DEDUCT', 'OUTBOUND') THEN ABS(f.change_qty)
                    ELSE 0
                END), 0) / #{days}, 2) AS dailyOutflow,
                ROUND(s.available_qty / NULLIF(COALESCE(SUM(CASE
                    WHEN f.operation_type IN ('DEDUCT', 'OUTBOUND') THEN ABS(f.change_qty)
                    ELSE 0
                END), 0) / #{days}, 0), 2) AS coverageDays,
                GREATEST(CEIL(COALESCE(SUM(CASE
                    WHEN f.operation_type IN ('DEDUCT', 'OUTBOUND') THEN ABS(f.change_qty)
                    ELSE 0
                END), 0) / #{days} * 10 - s.available_qty), 0) AS recommendedQty
            FROM inventory_stock s
            LEFT JOIN inventory_flow f
                ON f.sku_id = s.sku_id
                AND f.warehouse_id = s.warehouse_id
                AND f.created_at >= DATE_SUB(NOW(), INTERVAL #{days} DAY)
            WHERE s.deleted = 0
            GROUP BY s.id, s.sku_id, s.warehouse_id, s.available_qty
            HAVING outflowQty > 0 AND coverageDays < 5
            ORDER BY coverageDays ASC, outflowQty DESC
            LIMIT #{limit}
            """)
    List<InventoryRiskItem> selectRisks(@Param("days") int days, @Param("limit") int limit);
}
