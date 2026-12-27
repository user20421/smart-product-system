package com.smart.order.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

public interface AfterSaleMapper extends BaseMapper<AfterSaleEntity> {

    @Select("""
            SELECT COALESCE(SUM(refund_amount), 0)
            FROM after_sale
            WHERE order_id = #{orderId}
              AND status = 'COMPLETED'
              AND deleted = 0
            """)
    BigDecimal sumRefundedAmount(@Param("orderId") Long orderId);
}
