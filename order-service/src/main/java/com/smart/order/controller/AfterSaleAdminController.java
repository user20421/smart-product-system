package com.smart.order.controller;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.order.controller.response.AfterSaleResponse;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.service.AfterSaleService;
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
@RequestMapping("/api/admin/after-sales")
public class AfterSaleAdminController {

    private final AfterSaleService afterSaleService;

    public AfterSaleAdminController(AfterSaleService afterSaleService) {
        this.afterSaleService = afterSaleService;
    }

    @GetMapping
    public ApiResponse<PageResponse<AfterSaleResponse>> list(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于0") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页数量必须大于0")
            @Max(value = 100, message = "每页最多100条") long pageSize,
            @RequestParam(required = false) AfterSaleStatus status,
            @RequestParam(required = false) String orderNo
    ) {
        return ApiResponse.success(afterSaleService.listForAdmin(pageNum, pageSize, status, orderNo));
    }

    @GetMapping("/{id}")
    public ApiResponse<AfterSaleResponse> detail(@PathVariable Long id) {
        return ApiResponse.success(afterSaleService.detailById(id));
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<AfterSaleResponse> approve(@PathVariable Long id) {
        return ApiResponse.success(afterSaleService.approve(id));
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<AfterSaleResponse> reject(@PathVariable Long id) {
        return ApiResponse.success(afterSaleService.reject(id));
    }
}
