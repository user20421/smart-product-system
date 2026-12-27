package com.smart.order.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.order.infrastructure.po.OrderItemEntity;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface OrderItemMapper extends BaseMapper<OrderItemEntity> {

    @Select("SELECT * FROM order_item WHERE id = #{id} FOR UPDATE")
    OrderItemEntity lockById(@Param("id") Long id);
}
