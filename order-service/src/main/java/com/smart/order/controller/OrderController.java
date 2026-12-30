package com.smart.order.controller;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.order.controller.request.CreateOrderRequest;
import com.smart.order.controller.request.PayOrderRequest;
import com.smart.order.controller.response.OrderResponse;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.service.OrderService;
import com.smart.order.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    public OrderController(OrderService orderService, PaymentService paymentService) {
        this.orderService = orderService;
        this.paymentService = paymentService;
    }

    @PostMapping
    public ApiResponse<OrderResponse> create(
            @RequestHeader("X-User-Id") Long memberId,
            @Valid @RequestBody CreateOrderRequest request
    ) {
        return ApiResponse.success(orderService.create(memberId, request));
    }

    @GetMapping
    public ApiResponse<PageResponse<OrderResponse>> list(
            @RequestHeader("X-User-Id") Long memberId,
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于0") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于0")
            @Max(value = 100, message = "每页最多100条") long pageSize,
            @RequestParam(required = false) OrderStatus status
    ) {
        return ApiResponse.success(orderService.list(memberId, pageNum, pageSize, status));
    }

    @GetMapping("/cursor")
    public ApiResponse<CursorPageResponse<OrderResponse>> listAfter(
            @RequestHeader("X-User-Id") Long memberId,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于0")
            @Max(value = 100, message = "每页最多100条") long pageSize,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) @Size(max = 512, message = "分页游标过长") String cursor
    ) {
        return ApiResponse.success(orderService.listAfter(memberId, pageSize, status, cursor));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderResponse> detail(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        return ApiResponse.success(orderService.detail(memberId, id));
    }

    @PostMapping("/{id}/pay")
    public ApiResponse<OrderResponse> pay(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id,
            @Valid @RequestBody PayOrderRequest request
    ) {
        return ApiResponse.success(paymentService.pay(memberId, id, request));
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<OrderResponse> confirmReceipt(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        return ApiResponse.success(orderService.confirmReceipt(memberId, id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderResponse> cancel(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        return ApiResponse.success(orderService.cancel(memberId, id));
    }
}
