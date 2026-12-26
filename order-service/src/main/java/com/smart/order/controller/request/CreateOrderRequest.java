package com.smart.order.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
        @NotNull(message = "收货地址不能为空")
        @Positive(message = "收货地址ID必须大于0")
        Long addressId,

        @NotBlank(message = "请求编号不能为空")
        @Size(max = 64, message = "请求编号最多64个字符")
        String requestNo
) {
}
