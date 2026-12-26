package com.smart.inventory.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.smart.inventory.domain.enums.WarehouseStatus;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("warehouse")
public class WarehouseEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String code;

    private String name;

    private WarehouseStatus status;

    private LocalDateTime createdAt;

    private Long createdBy;

    private LocalDateTime updatedAt;

    private Long updatedBy;

    @Version
    private Integer version;

    @TableLogic
    private Integer deleted;
}
