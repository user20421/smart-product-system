package com.smart.product.domain.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum CategoryStatus {
    ENABLED("ENABLED"),
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    CategoryStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
