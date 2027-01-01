package com.smart.product.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("product_maintenance_audit")
public class ProductMaintenanceAuditEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String actionId;
    private Long adminId;
    private String actionType;
    private String status;
    private String message;
    private String previewJson;
    private String resultJson;
    private String actionCreatedAt;
    private String expiresAt;
    private String startedAt;
    private Boolean attempted;
    private LocalDateTime createdAt;
}
