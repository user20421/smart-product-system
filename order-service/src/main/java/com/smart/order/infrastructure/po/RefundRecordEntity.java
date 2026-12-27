package com.smart.order.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("refund_record")
public class RefundRecordEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String refundNo;

    private Long afterSaleId;

    private BigDecimal amount;

    private String channel;

    private String status;

    private LocalDateTime createdAt;
}
