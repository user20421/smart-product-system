package com.smart.member.controller.request;

import jakarta.validation.constraints.NotBlank;

public record MemberLoginRequest(
        @NotBlank(message = "用户名或手机号不能为空")
        String account,

        @NotBlank(message = "密码不能为空")
        String password
) {
}
