package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "catalog-service", contextId = "catalogMaintenanceClient", path = "/api/internal/products/maintenance", configuration = InspectionApiConfiguration.class)
public interface CatalogMaintenanceClient {

    @PostMapping("/reindex")
    ApiResponse<ReindexResponse> reindex();

    @PostMapping("/audit")
    ApiResponse<Void> recordAudit(@RequestHeader("X-Admin-Id") Long adminId, @RequestBody InspectionAuditRequest request);

    @GetMapping("/audit")
    ApiResponse<List<InspectionAuditRecord>> auditRecords(
            @RequestParam String actionId,
            @RequestHeader("X-Admin-Id") Long adminId
    );
}
