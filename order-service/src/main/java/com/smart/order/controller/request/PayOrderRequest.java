package com.smart.order.controller.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PayOrderRequest(
        @NotBlank(message = "支付请求编号不能为空")
        @Size(max = 64, message = "支付请求编号最多64个字符")
        String requestNo
) {
}
