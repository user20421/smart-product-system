package com.smart.member.controller.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressUpdateRequest(
        @NotBlank(message = "收件人不能为空")
        @Size(max = 64, message = "收件人不能超过64个字符")
        String receiverName,

        @NotBlank(message = "收件手机号不能为空")
        @Pattern(regexp = "^1[3-9]\\d{9}$", message = "收件手机号格式不正确")
        String receiverPhone,

        @NotBlank(message = "省份不能为空")
        @Size(max = 32, message = "省份不能超过32个字符")
        String province,

        @NotBlank(message = "城市不能为空")
        @Size(max = 32, message = "城市不能超过32个字符")
        String city,

        @NotBlank(message = "区县不能为空")
        @Size(max = 32, message = "区县不能超过32个字符")
        String district,

        @NotBlank(message = "详细地址不能为空")
        @Size(max = 255, message = "详细地址不能超过255个字符")
        String detail,

        Boolean isDefault,

        @NotNull(message = "版本号不能为空")
        @Min(value = 0, message = "版本号不能小于0")
        Integer version
) {
}
