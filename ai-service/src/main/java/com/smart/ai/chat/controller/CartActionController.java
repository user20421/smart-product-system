package com.smart.ai.chat.controller;

import com.smart.ai.chat.action.CartActionService;
import com.smart.ai.chat.dto.ActionRequest;
import com.smart.ai.chat.dto.CartActionDTO;
import com.smart.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member/ai/actions")
public class CartActionController {

    private final CartActionService cartActionService;

    public CartActionController(CartActionService cartActionService) {
        this.cartActionService = cartActionService;
    }

    @PostMapping("/{actionId}/confirm")
    public ApiResponse<CartActionDTO> confirm(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable String actionId,
            @Valid @RequestBody ActionRequest request
    ) {
        return ApiResponse.success(cartActionService.confirm(memberId, request.conversationId(), actionId));
    }

    @PostMapping("/{actionId}/cancel")
    public ApiResponse<CartActionDTO> cancel(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable String actionId,
            @Valid @RequestBody ActionRequest request
    ) {
        return ApiResponse.success(cartActionService.cancel(memberId, request.conversationId(), actionId));
    }
}
