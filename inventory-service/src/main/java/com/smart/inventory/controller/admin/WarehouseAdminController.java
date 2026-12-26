package com.smart.inventory.controller.admin;

import com.smart.inventory.common.api.ApiResponse;
import com.smart.inventory.controller.admin.response.WarehouseResponse;
import com.smart.inventory.service.WarehouseService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/warehouses")
public class WarehouseAdminController {

    private final WarehouseService warehouseService;

    public WarehouseAdminController(WarehouseService warehouseService) {
        this.warehouseService = warehouseService;
    }

    @GetMapping
    public ApiResponse<List<WarehouseResponse>> getEnabledWarehouses() {
        return ApiResponse.success(warehouseService.getEnabledWarehouses());
    }
}
