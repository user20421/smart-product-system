package com.smart.cart.controller.internal;

import com.smart.cart.controller.response.CartItemResponse;
import com.smart.cart.service.CartService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/cart")
public class InternalCartController {

    private final CartService cartService;

    public InternalCartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping("/{memberId}/selected")
    public List<CartItemResponse> getSelected(@PathVariable Long memberId) {
        return cartService.getSelectedForOrder(memberId);
    }

    @DeleteMapping("/{memberId}/items")
    public void removeOrderedItems(@PathVariable Long memberId, @RequestBody List<Long> itemIds) {
        cartService.removeOrderedItems(memberId, itemIds);
    }
}
