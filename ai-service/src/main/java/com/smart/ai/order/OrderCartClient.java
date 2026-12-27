package com.smart.ai.order;

import com.smart.ai.order.dto.CartAddResultDTO;
import com.smart.ai.order.dto.CartDTO;
import com.smart.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "order-service", contextId = "orderAiCartClient", path = "/api/internal/cart/members", configuration = OrderApiConfiguration.class)
public interface OrderCartClient {

    @GetMapping("/{memberId}")
    ApiResponse<CartDTO> get(@PathVariable Long memberId);

    @PostMapping("/{memberId}/items")
    ApiResponse<CartAddResultDTO> addOnce(@PathVariable Long memberId, @RequestBody AddCartRequest request);

    record AddCartRequest(Long skuId, Integer quantity) {
    }
}
