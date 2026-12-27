package com.smart.inventory.domain.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum InventoryOperationType {
    INBOUND("INBOUND"),
    OUTBOUND("OUTBOUND"),
    RESERVE("RESERVE"),
    RELEASE("RELEASE"),
    DEDUCT("DEDUCT"),
    RESTOCK("RESTOCK");

    @EnumValue
    private final String code;

    InventoryOperationType(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
