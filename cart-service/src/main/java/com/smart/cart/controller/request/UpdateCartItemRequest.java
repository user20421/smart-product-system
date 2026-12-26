package com.smart.cart.controller.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateCartItemRequest(
        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量必须大于0")
        @Max(value = 99, message = "单个SKU最多添加99件")
        Integer quantity,

        @NotNull(message = "选中状态不能为空")
        Boolean selected,

        @NotNull(message = "版本号不能为空")
        @Min(value = 0, message = "版本号不能小于0")
        Integer version
) {
}
