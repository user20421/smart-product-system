package com.smart.inventory.infrastructure.po;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.smart.inventory.domain.enums.InventoryOperationType;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("inventory_flow")
public class InventoryFlowEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String flowNo;

    private String requestNo;

    private Long warehouseId;

    private Long skuId;

    private String bizType;

    private InventoryOperationType operationType;

    private Long changeQty;

    private Long beforeQty;

    private Long afterQty;

    private Long operatorId;

    private String remark;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createdAt;
}
