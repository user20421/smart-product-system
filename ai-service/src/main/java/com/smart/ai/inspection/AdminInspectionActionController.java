package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/inspections/actions")
public class AdminInspectionActionController {

    private final AgentInspectionActionClient actionClient;

    public AdminInspectionActionController(AgentInspectionActionClient actionClient) {
        this.actionClient = actionClient;
    }

    @PostMapping("/reindex/prepare")
    public ApiResponse<InspectionAction> prepare(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(actionClient.prepare(adminId));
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
}
