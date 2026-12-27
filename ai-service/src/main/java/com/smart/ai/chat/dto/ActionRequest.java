package com.smart.ai.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ActionRequest(
        @NotBlank(message = "会话ID不能为空")
        @Size(max = 64, message = "会话ID不能超过64个字符")
        String conversationId
) {
}
