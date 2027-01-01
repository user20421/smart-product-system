package com.smart.ai.inspection;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "agent-service", contextId = "agentInspectionActionClient", path = "/api/agent/inspections/actions", configuration = InspectionApiConfiguration.class)
public interface AgentInspectionActionClient {

    @PostMapping("/reindex/prepare")
    InspectionAction prepare(@RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/current")
    InspectionAction current(@RequestHeader("X-Admin-Id") Long adminId);

    @PostMapping("/{actionId}/confirm")
    InspectionAction confirm(@PathVariable String actionId, @RequestHeader("X-Admin-Id") Long adminId);

    @PostMapping("/{actionId}/cancel")
    InspectionAction cancel(@PathVariable String actionId, @RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/{actionId}")
    InspectionAction refresh(@PathVariable String actionId, @RequestHeader("X-Admin-Id") Long adminId);
}
