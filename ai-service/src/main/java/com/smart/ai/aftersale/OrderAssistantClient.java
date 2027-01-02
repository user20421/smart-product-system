package com.smart.ai.aftersale;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "order-service", contextId = "orderAssistantClient", path = "/api/internal/orders/assistant", configuration = AssistantApiConfiguration.class)
public interface OrderAssistantClient {

    @GetMapping("/context/{afterSaleId}")
    AfterSaleReviewContext context(@PathVariable Long afterSaleId);

    @GetMapping("/settings")
    AfterSaleAssistantSettingResponse settings();

    @GetMapping("/automatic-statistics")
    AfterSaleAutomaticStatisticsResponse automaticStatistics();

    @GetMapping("/pending-automatic")
    List<Long> pendingAutomatic(@RequestParam int limit, @RequestParam String mode);

    @PutMapping("/settings")
    AfterSaleAssistantSettingResponse updateSettings(
            @RequestHeader("X-Admin-Id") Long adminId,
            @RequestBody UpdateAfterSaleAssistantSettingRequest request
    );

    @PostMapping("/execute")
    AfterSaleReviewResult execute(@RequestBody AfterSaleReviewExecutionRequest request);

    @GetMapping("/result/{afterSaleId}")
    AfterSaleReviewResult result(@PathVariable Long afterSaleId);

    @PostMapping("/audit")
    AuditWriteResponse recordAudit(@RequestHeader("X-Admin-Id") Long adminId, @RequestBody AfterSaleReviewAuditRequest request);

    @GetMapping("/audit")
    List<AfterSaleReviewAuditResponse> auditRecords(
            @RequestParam String reviewId,
            @RequestHeader("X-Admin-Id") Long adminId
    );
}
