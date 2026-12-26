package com.smart.order.infrastructure.client;

import com.smart.order.infrastructure.client.dto.CartItemDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

@FeignClient(name = "cart-service", path = "/api/internal/cart")
public interface CartClient {

    @GetMapping("/{memberId}/selected")
    List<CartItemDTO> getSelected(@PathVariable("memberId") Long memberId);

    @DeleteMapping("/{memberId}/items")
    void removeOrderedItems(@PathVariable("memberId") Long memberId, @RequestBody List<Long> itemIds);
}
