package com.smart.order.assistant;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/orders/assistant")
public class InternalAfterSaleAssistantController {

    private final AfterSaleAssistantService assistantService;

    public InternalAfterSaleAssistantController(AfterSaleAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @GetMapping("/context/{afterSaleId}")
    public AfterSaleReviewContext context(@PathVariable Long afterSaleId) {
        return assistantService.context(afterSaleId);
    }

    @GetMapping("/settings")
    public AssistantSettingResponse settings() {
        return assistantService.settings();
    }

    @GetMapping("/automatic-statistics")
    public AfterSaleAutomaticStatisticsResponse automaticStatistics() {
        return assistantService.automaticStatistics();
    }

    @GetMapping("/pending-automatic")
    public List<Long> pendingAutomatic(@RequestParam(defaultValue = "2") int limit, @RequestParam AssistantMode mode) {
        return assistantService.pendingAutomatic(limit, mode);
    }

    @PutMapping("/settings")
    public AssistantSettingResponse updateSettings(
            @RequestHeader("X-Admin-Id") Long adminId,
            @Valid @RequestBody UpdateAssistantSettingRequest request
    ) {
        return assistantService.updateSettings(adminId, request);
    }

    @PostMapping("/execute")
    public AfterSaleReviewResult execute(@Valid @RequestBody AfterSaleReviewExecutionRequest request) {
        return assistantService.execute(request);
    }

    @GetMapping("/result/{afterSaleId}")
    public AfterSaleReviewResult result(@PathVariable Long afterSaleId) {
        return assistantService.result(afterSaleId);
    }

    @PostMapping("/audit")
    public AuditWriteResponse audit(
            @RequestHeader("X-Admin-Id") Long adminId,
            @Valid @RequestBody AfterSaleReviewAuditRequest request
    ) {
        assistantService.audit(adminId, request);
        return new AuditWriteResponse("RECORDED");
    }

    @GetMapping("/audit")
    public List<AfterSaleReviewAuditResponse> auditRecords(
            @RequestParam String reviewId,
            @RequestHeader("X-Admin-Id") Long adminId
    ) {
        return assistantService.auditRecords(reviewId, adminId);
    }
}
