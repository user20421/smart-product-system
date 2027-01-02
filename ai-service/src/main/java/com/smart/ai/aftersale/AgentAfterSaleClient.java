package com.smart.ai.aftersale;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "agent-service", contextId = "agentAfterSaleClient", path = "/api/agent/after-sales", configuration = AssistantApiConfiguration.class)
public interface AgentAfterSaleClient {

    @PostMapping("/{afterSaleId}/review")
    AfterSaleReviewView review(@PathVariable Long afterSaleId, @RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/reviews/{reviewId}")
    AfterSaleReviewView review(@PathVariable String reviewId, @RequestHeader("X-Admin-Id") Long adminId);

    @PostMapping("/reviews/{reviewId}/confirm")
    AfterSaleReviewView confirm(
            @PathVariable String reviewId,
            @RequestParam String decision,
            @RequestHeader("X-Admin-Id") Long adminId
    );

    @PostMapping("/reviews/{reviewId}/cancel")
    AfterSaleReviewView cancel(@PathVariable String reviewId, @RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/auto/status")
    AfterSaleAutoStatusResponse autoStatus(@RequestHeader("X-Admin-Id") Long adminId);

    @GetMapping("/reviews/{reviewId}/audit")
    List<AfterSaleReviewAuditResponse> audit(
            @PathVariable String reviewId,
            @RequestHeader("X-Admin-Id") Long adminId
    );
}
