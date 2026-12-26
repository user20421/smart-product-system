package com.smart.product.domain.enums;

import com.baomidou.mybatisplus.annotation.EnumValue;
import com.fasterxml.jackson.annotation.JsonValue;

public enum ProductStatus {
    DRAFT("DRAFT"),
    PENDING("PENDING"),
    APPROVED("APPROVED"),
    ON_SHELF("ON_SHELF"),
    OFF_SHELF("OFF_SHELF"),
    REJECTED("REJECTED");

    @EnumValue
    private final String code;

    ProductStatus(String code) {
        this.code = code;
    }

    @JsonValue
    public String getCode() {
        return code;
    }
}
