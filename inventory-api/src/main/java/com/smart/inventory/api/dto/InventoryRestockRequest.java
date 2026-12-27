package com.smart.inventory.api.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record InventoryRestockRequest(
        @NotNull(message = "会员ID不能为空")
        @Positive(message = "会员ID必须大于0")
        Long memberId,

        @NotBlank(message = "售后单号不能为空")
        @Size(max = 40, message = "售后单号最多40个字符")
        String afterSaleNo,

        @NotBlank(message = "订单号不能为空")
        @Size(max = 40, message = "订单号最多40个字符")
        String orderNo,

        @NotNull(message = "SKU ID不能为空")
        @Positive(message = "SKU ID必须大于0")
        Long skuId,

        @NotNull(message = "数量不能为空")
        @Min(value = 1, message = "数量必须大于0")
        Integer quantity
) {
}
