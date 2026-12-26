package com.smart.cart.controller.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AddCartItemRequest(
        @NotNull(message = "SKU ID不能为空")
        @Positive(message = "SKU ID必须大于0")
        Long skuId,

        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量必须大于0")
        @Max(value = 99, message = "单个SKU最多添加99件")
        Integer quantity
) {
}
