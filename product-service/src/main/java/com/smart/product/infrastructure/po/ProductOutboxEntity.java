package com.smart.product.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("product_outbox")
public class ProductOutboxEntity {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String eventId;

    private String eventType;

    private String aggregateId;

    private String payload;

    private String status;

    private Integer retryCount;

    private LocalDateTime nextRetryAt;

    private LocalDateTime createdAt;

    private LocalDateTime publishedAt;

    @Version
    private Integer version;
}
