package com.smart.cart.service;

import com.smart.cart.controller.request.AddCartItemRequest;
import com.smart.cart.controller.response.CartAddResult;
import com.smart.cart.controller.response.CartResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DuplicateKeyException;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiCartServiceTest {

    @Mock
    private CartService cartService;

    @Test
    void shouldReturnTraditionalAddResult() {
        AiCartService service = new AiCartService(cartService);
        AddCartItemRequest request = new AddCartItemRequest(20000L, 1);
        CartResponse cart = new CartResponse(List.of(), 1, new BigDecimal("4999.00"), 1, new BigDecimal("4999.00"));
        when(cartService.addItemOnce(1001L, request)).thenReturn(new CartAddResult(true, cart));

        assertTrue(service.addOnce(1001L, request).added());
    }

    @Test
    void shouldTreatDuplicateInsertAsAlreadyPresent() {
        AiCartService service = new AiCartService(cartService);
        AddCartItemRequest request = new AddCartItemRequest(20000L, 1);
        CartResponse cart = new CartResponse(List.of(), 1, new BigDecimal("4999.00"), 1, new BigDecimal("4999.00"));
        when(cartService.addItemOnce(1001L, request)).thenThrow(new DuplicateKeyException("duplicate"));
        when(cartService.getCart(1001L)).thenReturn(cart);

        assertFalse(service.addOnce(1001L, request).added());
    }
}
