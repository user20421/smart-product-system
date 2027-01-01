package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/inspections/audit")
public class InternalInspectionAuditController {

    private final CatalogMaintenanceClient maintenanceClient;

    public InternalInspectionAuditController(CatalogMaintenanceClient maintenanceClient) {
        this.maintenanceClient = maintenanceClient;
    }

    @PostMapping
    public ApiResponse<Void> record(
            @RequestHeader("X-Admin-Id") Long adminId,
            @Valid @RequestBody InspectionAuditRequest request
    ) {
        maintenanceClient.recordAudit(adminId, request);
        return ApiResponse.success(null);
    }
}
