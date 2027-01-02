package com.smart.order.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("after_sale_review_audit")
public class AfterSaleReviewAuditEntity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String reviewId;
    private Long adminId;
    private Long afterSaleId;
    private Integer afterSaleVersion;
    private String mode;
    private String status;
    private String decision;
    private String summary;
    private String analysisJson;
    private String criticJson;
    private String rulesJson;
    private String resultJson;
    private String message;
    private LocalDateTime createdAt;
}
