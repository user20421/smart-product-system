package com.smart.ai.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @Size(max = 64, message = "会话ID不能超过64个字符")
        String conversationId,

        @NotBlank(message = "请输入要咨询的内容")
        @Size(max = 2000, message = "单次提问不能超过2000个字符")
        String message
) {
}
