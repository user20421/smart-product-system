package com.smart.ai.inspection;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "agent-service", contextId = "agentInspectionClient", path = "/api/agent/inspections", configuration = InspectionApiConfiguration.class)
public interface AgentInspectionClient {

    @PostMapping("/run")
    InspectionReport run(@RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/latest")
    InspectionReport latest(@RequestHeader("X-Admin-Id") Long adminId);
}
