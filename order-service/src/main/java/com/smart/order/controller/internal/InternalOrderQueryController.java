package com.smart.order.controller.internal;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.service.OrderService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/internal/orders")
public class InternalOrderQueryController {

    private final OrderService orderService;

    public InternalOrderQueryController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/members/{memberId}/recent")
    public ApiResponse<PageResponse<OrderResponse>> recent(
            @PathVariable Long memberId,
            @RequestParam(defaultValue = "5") @Min(1) @Max(5) int limit
    ) {
        return ApiResponse.success(orderService.list(memberId, 1, limit, null));
    }

    @GetMapping("/members/{memberId}/{orderId}")
    public ApiResponse<OrderResponse> detail(@PathVariable Long memberId, @PathVariable Long orderId) {
        return ApiResponse.success(orderService.detail(memberId, orderId));
    }
}
