package com.smart.order.infrastructure.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.smart.order.domain.enums.AfterSaleStatus;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("after_sale")
public class AfterSaleEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String afterSaleNo;

    private Long orderId;

    private String orderNo;

    private Long memberId;

    private String requestNo;

    private AfterSaleStatus status;

    private String reason;

    private Integer totalQuantity;

    private BigDecimal refundAmount;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;

    @TableField(fill = FieldFill.INSERT)
    private Long createdBy;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updatedAt;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;

    private LocalDateTime reviewedAt;

    private LocalDateTime completedAt;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
