package com.smart.order.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("after_sale_item")
public class AfterSaleItemEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private Long afterSaleId;

    private Long orderItemId;

    private Long skuId;

    private Integer quantity;

    private BigDecimal unitPrice;

    private BigDecimal refundAmount;

    private LocalDateTime createdAt;
}
