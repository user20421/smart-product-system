package com.smart.order.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.order.infrastructure.po.AfterSaleItemEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

public interface AfterSaleItemMapper extends BaseMapper<AfterSaleItemEntity> {

    @Select("""
            SELECT order_item_id, SUM(quantity) AS quantity
            FROM after_sale_item
            WHERE after_sale_id IN (
                SELECT id FROM after_sale
                WHERE order_id = #{orderId}
                  AND status IN ('PENDING', 'APPROVED', 'COMPLETED')
                  AND deleted = 0
            )
            GROUP BY order_item_id
            """)
    List<AfterSaleItemQuantity> selectCommittedByOrderId(@Param("orderId") Long orderId);

    @Select("""
            SELECT order_item_id, SUM(quantity) AS quantity
            FROM after_sale_item
            WHERE after_sale_id IN (
                SELECT id FROM after_sale
                WHERE order_id = #{orderId}
                  AND status = 'COMPLETED'
                  AND deleted = 0
            )
            GROUP BY order_item_id
            """)
    List<AfterSaleItemQuantity> selectRefundedByOrderId(@Param("orderId") Long orderId);
}
