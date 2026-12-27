package com.smart.cart.service;

import com.smart.cart.controller.request.AddCartItemRequest;
import com.smart.cart.controller.response.CartAddResult;
import com.smart.cart.controller.response.CartResponse;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class AiCartService {

    private final CartService cartService;

    public AiCartService(CartService cartService) {
        this.cartService = cartService;
    }

    public CartResponse getCart(Long memberId) {
        return cartService.getCart(memberId);
    }

    public CartAddResult addOnce(Long memberId, AddCartItemRequest request) {
        try {
            return cartService.addItemOnce(memberId, request);
        } catch (DuplicateKeyException exception) {
            return new CartAddResult(false, cartService.getCart(memberId));
        }
    }
}
