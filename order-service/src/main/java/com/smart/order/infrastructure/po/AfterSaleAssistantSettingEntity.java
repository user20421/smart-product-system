package com.smart.order.infrastructure.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import com.smart.order.assistant.AssistantMode;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("after_sale_assistant_setting")
public class AfterSaleAssistantSettingEntity {

    @TableId(type = IdType.INPUT)
    private Long id;

    private AssistantMode mode;
    private BigDecimal autoApproveMaxAmount;
    private Integer afterSaleMaxAgeDays;
    private Boolean autoRejectEnabled;
    private LocalDateTime updatedAt;
    private Long updatedBy;

    @Version
    private Integer version;
}
