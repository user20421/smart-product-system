package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/inspections")
public class AdminInspectionController {

    private final AgentInspectionClient agentInspectionClient;

    public AdminInspectionController(AgentInspectionClient agentInspectionClient) {
        this.agentInspectionClient = agentInspectionClient;
    }

    @PostMapping("/run")
    public ApiResponse<InspectionReport> run(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(agentInspectionClient.run(adminId));
    }

    @GetMapping("/latest")
    public ApiResponse<InspectionReport> latest(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(agentInspectionClient.latest(adminId));
    }
}
