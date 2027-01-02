package com.smart.ai.aftersale;

import com.smart.common.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.validation.annotation.Validated;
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

@Validated
@RestController
@RequestMapping("/api/admin/after-sales/assistant")
public class AdminAfterSaleAssistantController {

    private final OrderAssistantClient orderClient;
    private final AgentAfterSaleClient agentClient;

    public AdminAfterSaleAssistantController(OrderAssistantClient orderClient, AgentAfterSaleClient agentClient) {
        this.orderClient = orderClient;
        this.agentClient = agentClient;
    }

    @GetMapping("/settings")
    public ApiResponse<AfterSaleAssistantSettingResponse> settings() {
        return ApiResponse.success(orderClient.settings());
    }

    @PutMapping("/settings")
    public ApiResponse<AfterSaleAssistantSettingResponse> updateSettings(
            @RequestHeader("X-User-Id") Long adminId,
            @Valid @RequestBody UpdateAfterSaleAssistantSettingRequest request
    ) {
        return ApiResponse.success(orderClient.updateSettings(adminId, request));
    }

    @GetMapping("/auto/status")
    public ApiResponse<AfterSaleAutoStatusResponse> autoStatus(@RequestHeader("X-User-Id") Long adminId) {
        return ApiResponse.success(agentClient.autoStatus(adminId));
    }

    @PostMapping("/{afterSaleId}/review")
    public ApiResponse<AfterSaleReviewView> review(
            @PathVariable Long afterSaleId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(agentClient.review(afterSaleId, adminId));
    }

    @GetMapping("/reviews/{reviewId}")
    public ApiResponse<AfterSaleReviewView> review(
            @PathVariable String reviewId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(agentClient.review(reviewId, adminId));
    }

    @PostMapping("/reviews/{reviewId}/confirm")
    public ApiResponse<AfterSaleReviewView> confirm(
            @PathVariable String reviewId,
            @RequestParam @Pattern(regexp = "APPROVE|REJECT") String decision,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(agentClient.confirm(reviewId, decision, adminId));
    }

    @PostMapping("/reviews/{reviewId}/cancel")
    public ApiResponse<AfterSaleReviewView> cancel(
            @PathVariable String reviewId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(agentClient.cancel(reviewId, adminId));
    }

    @GetMapping("/reviews/{reviewId}/audit")
    public ApiResponse<List<AfterSaleReviewAuditResponse>> audit(
            @PathVariable String reviewId,
            @RequestHeader("X-User-Id") Long adminId
    ) {
        return ApiResponse.success(agentClient.audit(reviewId, adminId));
    }
}
