package com.smart.inventory.domain.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum WarehouseStatus {
    ENABLED("ENABLED"),
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    WarehouseStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
