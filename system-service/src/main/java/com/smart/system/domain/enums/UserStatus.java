package com.smart.system.domain.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum UserStatus {
    ENABLED("ENABLED"),
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    UserStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
