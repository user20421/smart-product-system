package com.smart.cart.controller;

import com.smart.common.api.ApiResponse;
import com.smart.cart.controller.request.AddCartItemRequest;
import com.smart.cart.controller.request.UpdateCartItemRequest;
import com.smart.cart.controller.response.CartResponse;
import com.smart.cart.service.CartService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public ApiResponse<CartResponse> getCart(@RequestHeader("X-User-Id") Long memberId) {
        return ApiResponse.success(cartService.getCart(memberId));
    }

    @PostMapping("/items")
    public ApiResponse<CartResponse> addItem(
            @RequestHeader("X-User-Id") Long memberId,
            @Valid @RequestBody AddCartItemRequest request
    ) {
        return ApiResponse.success(cartService.addItem(memberId, request));
    }

    @PutMapping("/items/{id}")
    public ApiResponse<CartResponse> updateItem(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id,
            @Valid @RequestBody UpdateCartItemRequest request
    ) {
        return ApiResponse.success(cartService.updateItem(memberId, id, request));
    }

    @DeleteMapping("/items/{id}")
    public ApiResponse<CartResponse> deleteItem(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        return ApiResponse.success(cartService.deleteItem(memberId, id));
    }
}
