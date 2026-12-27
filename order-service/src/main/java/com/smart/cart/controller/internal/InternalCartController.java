package com.smart.cart.controller.internal;

import com.smart.cart.controller.request.AddCartItemRequest;
import com.smart.cart.controller.response.CartAddResult;
import com.smart.cart.controller.response.CartResponse;
import com.smart.cart.service.AiCartService;
import com.smart.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/cart/members")
public class InternalCartController {

    private final AiCartService aiCartService;

    public InternalCartController(AiCartService aiCartService) {
        this.aiCartService = aiCartService;
    }

    @GetMapping("/{memberId}")
    public ApiResponse<CartResponse> getCart(@PathVariable Long memberId) {
        return ApiResponse.success(aiCartService.getCart(memberId));
    }

    @PostMapping("/{memberId}/items")
    public ApiResponse<CartAddResult> addOnce(
            @PathVariable Long memberId,
            @Valid @RequestBody AddCartItemRequest request
    ) {
        return ApiResponse.success(aiCartService.addOnce(memberId, request));
    }
}
