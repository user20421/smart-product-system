package com.smart.search.inspection;

import com.smart.common.api.ApiResponse;
import com.smart.product.service.ProductService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/products/maintenance")
public class InternalProductMaintenanceController {

    private final ProductService productService;
    private final ProductMaintenanceAuditService auditService;

    public InternalProductMaintenanceController(ProductService productService, ProductMaintenanceAuditService auditService) {
        this.productService = productService;
        this.auditService = auditService;
    }

    @PostMapping("/reindex")
    public ApiResponse<ReindexResponse> reindex() {
        return ApiResponse.success(new ReindexResponse(productService.reindexAll()));
    }

    @PostMapping("/audit")
    public ApiResponse<Void> recordAudit(
            @RequestHeader("X-Admin-Id") Long adminId,
            @Valid @RequestBody MaintenanceAuditRequest request
    ) {
        auditService.record(adminId, request);
        return ApiResponse.success(null);
    }

    @GetMapping("/audit")
    public ApiResponse<List<MaintenanceAuditResponse>> auditRecords(
            @RequestParam String actionId,
            @RequestHeader("X-Admin-Id") Long adminId
    ) {
        return ApiResponse.success(auditService.list(actionId, adminId));
    }
}
