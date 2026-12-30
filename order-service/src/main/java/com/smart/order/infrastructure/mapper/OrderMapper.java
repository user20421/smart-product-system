package com.smart.order.infrastructure.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.po.OrderEntity;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface OrderMapper extends BaseMapper<OrderEntity> {

    List<OrderEntity> selectMemberPage(
            @Param("memberId") Long memberId,
            @Param("status") OrderStatus status,
            @Param("offset") long offset,
            @Param("limit") long limit
    );

    long countMemberPage(@Param("memberId") Long memberId, @Param("status") OrderStatus status);

    List<OrderEntity> selectAdminPage(
            @Param("status") OrderStatus status,
            @Param("orderNo") String orderNo,
            @Param("offset") long offset,
            @Param("limit") long limit
    );

    long countAdminPage(@Param("status") OrderStatus status, @Param("orderNo") String orderNo);
}
