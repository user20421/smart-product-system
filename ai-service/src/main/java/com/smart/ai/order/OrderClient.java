package com.smart.ai.order;

import com.smart.ai.order.dto.OrderDTO;
import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service", contextId = "orderAiClient", path = "/api/internal/orders", configuration = OrderApiConfiguration.class)
public interface OrderClient {

    @GetMapping("/members/{memberId}/recent")
    ApiResponse<PageResponse<OrderDTO>> recent(@PathVariable Long memberId, @RequestParam int limit);

    @GetMapping("/members/{memberId}/{orderId}")
    ApiResponse<OrderDTO> detail(@PathVariable Long memberId, @PathVariable Long orderId);
}
