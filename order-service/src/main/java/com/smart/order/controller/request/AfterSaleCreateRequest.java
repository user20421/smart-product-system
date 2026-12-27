package com.smart.order.controller.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public record AfterSaleCreateRequest(
        @NotBlank(message = "请求号不能为空")
        @Size(max = 64, message = "请求号最多64个字符")
        String requestNo,

        @Size(max = 500, message = "售后原因最多500个字符")
        String reason,

        @NotEmpty(message = "请选择要退货的商品")
        List<@Valid Item> items
) {
    public record Item(
            @NotNull(message = "订单明细ID不能为空")
            @Positive(message = "订单明细ID必须大于0")
            Long orderItemId,

            @NotNull(message = "退货数量不能为空")
            @Min(value = 1, message = "退货数量必须大于0")
            Integer quantity
    ) {
    }
}
