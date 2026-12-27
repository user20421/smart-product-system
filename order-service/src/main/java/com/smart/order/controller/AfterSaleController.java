package com.smart.order.controller;

import com.smart.common.api.ApiResponse;
import com.smart.order.controller.request.AfterSaleCreateRequest;
import com.smart.order.controller.response.AfterSaleResponse;
import com.smart.order.service.AfterSaleService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/orders")
public class AfterSaleController {

    private final AfterSaleService afterSaleService;

    public AfterSaleController(AfterSaleService afterSaleService) {
        this.afterSaleService = afterSaleService;
    }

    @PostMapping("/{orderId}/after-sales")
    public ApiResponse<AfterSaleResponse> apply(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long orderId,
            @Valid @RequestBody AfterSaleCreateRequest request
    ) {
        return ApiResponse.success(afterSaleService.apply(memberId, orderId, request));
    }

    @GetMapping("/{orderId}/after-sales")
    public ApiResponse<List<AfterSaleResponse>> list(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long orderId
    ) {
        return ApiResponse.success(afterSaleService.listForMember(memberId, orderId));
    }

    @GetMapping("/after-sales/{afterSaleId}")
    public ApiResponse<AfterSaleResponse> detail(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long afterSaleId
    ) {
        return ApiResponse.success(afterSaleService.detailForMember(memberId, afterSaleId));
    }
}
