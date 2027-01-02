package com.smart.order.assistant;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum AssistantMode {
    PREVIEW("PREVIEW"),
    SINGLE_AUTO("SINGLE_AUTO"),
    ALL_AUTO("ALL_AUTO"),
    DISABLED("DISABLED");

    @EnumValue
    private final String code;

    AssistantMode(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
