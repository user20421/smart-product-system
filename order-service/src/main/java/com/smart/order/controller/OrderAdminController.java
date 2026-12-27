package com.smart.order.controller;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.service.OrderService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/admin/orders")
public class OrderAdminController {

    private final OrderService orderService;

    public OrderAdminController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping
    public ApiResponse<PageResponse<OrderResponse>> list(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于0") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于0")
            @Max(value = 100, message = "每页最多100条") long pageSize,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) String orderNo
    ) {
        return ApiResponse.success(orderService.listForAdmin(pageNum, pageSize, status, orderNo));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderResponse> detail(@PathVariable Long id) {
        return ApiResponse.success(orderService.detailById(id));
    }

    @PostMapping("/{id}/ship")
    public ApiResponse<OrderResponse> ship(@PathVariable Long id) {
        return ApiResponse.success(orderService.ship(id));
    }
}
