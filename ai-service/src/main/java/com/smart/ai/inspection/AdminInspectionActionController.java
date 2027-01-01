package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/inspections/actions")
public class AdminInspectionActionController {

    private final AgentInspectionActionClient actionClient;
    private final CatalogMaintenanceClient maintenanceClient;

    public AdminInspectionActionController(
            AgentInspectionActionClient actionClient,
            CatalogMaintenanceClient maintenanceClient
    ) {
        this.actionClient = actionClient;
        this.maintenanceClient = maintenanceClient;
    }

    @PostMapping("/reindex/prepare")
    public ApiResponse<InspectionAction> prepare(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(actionClient.prepare(adminId));
    }

    @GetMapping("/current")
    public ApiResponse<InspectionAction> current(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(actionClient.current(adminId));
    }

    @PostMapping("/{actionId}/confirm")
    public ApiResponse<InspectionAction> confirm(
            @PathVariable String actionId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(actionClient.confirm(actionId, adminId));
    }

    @PostMapping("/{actionId}/cancel")
    public ApiResponse<InspectionAction> cancel(
            @PathVariable String actionId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(actionClient.cancel(actionId, adminId));
    }

    @GetMapping("/{actionId}")
    public ApiResponse<InspectionAction> refresh(
            @PathVariable String actionId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(actionClient.refresh(actionId, adminId));
    }

    @GetMapping("/{actionId}/audit")
    public ApiResponse<List<InspectionAuditRecord>> audit(
            @PathVariable String actionId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(maintenanceClient.auditRecords(actionId, adminId).data());
    }
}
