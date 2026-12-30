package com.smart.inventory.controller.admin;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.inventory.controller.admin.request.StockAdjustRequest;
import com.smart.inventory.controller.admin.response.InventoryFlowResponse;
import com.smart.inventory.controller.admin.response.InventoryStockResponse;
import com.smart.inventory.controller.admin.response.StockAdjustResponse;
import com.smart.inventory.service.InventoryStockService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/admin/inventory")
public class InventoryAdminController {

    private final InventoryStockService inventoryStockService;

    public InventoryAdminController(InventoryStockService inventoryStockService) {
        this.inventoryStockService = inventoryStockService;
    }

    @GetMapping("/stocks")
    public ApiResponse<PageResponse<InventoryStockResponse>> getStocks(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于或等于1") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,
            @RequestParam(required = false) @Positive(message = "仓库ID必须大于0") Long warehouseId,
            @RequestParam(required = false) @Positive(message = "SKU ID必须大于0") Long skuId
    ) {
        return ApiResponse.success(inventoryStockService.getStocks(pageNum, pageSize, warehouseId, skuId));
    }

    @GetMapping("/flows")
    public ApiResponse<PageResponse<InventoryFlowResponse>> getFlows(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于或等于1") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,
            @RequestParam(required = false) @Positive(message = "仓库ID必须大于0") Long warehouseId,
            @RequestParam(required = false) @Positive(message = "SKU ID必须大于0") Long skuId
    ) {
        return ApiResponse.success(inventoryStockService.getFlows(pageNum, pageSize, warehouseId, skuId));
    }

    @PostMapping("/stocks/inbound")
    public ApiResponse<StockAdjustResponse> inbound(
            @Valid @RequestBody StockAdjustRequest request,
            @RequestHeader(value = "X-User-Id", defaultValue = "0") Long operatorId
    ) {
        return ApiResponse.success(inventoryStockService.inbound(request, operatorId));
    }

    @PostMapping("/stocks/outbound")
    public ApiResponse<StockAdjustResponse> outbound(
            @Valid @RequestBody StockAdjustRequest request,
            @RequestHeader(value = "X-User-Id", defaultValue = "0") Long operatorId
    ) {
        return ApiResponse.success(inventoryStockService.outbound(request, operatorId));
    }
}
