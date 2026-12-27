package com.smart.ai.chat.controller;

import com.smart.ai.chat.dto.ChatRequest;
import com.smart.ai.chat.dto.ChatResponse;
import com.smart.ai.chat.service.ChatService;
import com.smart.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member/ai")
public class ChatController {

    private final ChatService chatService;

    public ChatController(ChatService chatService) {
        this.chatService = chatService;
    }

    @PostMapping("/chat")
    public ApiResponse<ChatResponse> chat(
            @RequestHeader("X-User-Id") Long memberId,
            @Valid @RequestBody ChatRequest request
    ) {
        return ApiResponse.success(chatService.chat(memberId, request));
    }

    @DeleteMapping("/conversations/{conversationId}")
    public ApiResponse<Void> clearConversation(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable String conversationId
    ) {
        chatService.clearConversation(memberId, conversationId);
        return ApiResponse.success(null);
    }
}
