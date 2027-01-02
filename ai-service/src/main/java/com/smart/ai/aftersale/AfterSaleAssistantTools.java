package com.smart.ai.aftersale;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
public class AfterSaleAssistantTools {

    private final OrderAssistantClient orderClient;
    private final ObjectMapper objectMapper;

    public AfterSaleAssistantTools(OrderAssistantClient orderClient, ObjectMapper objectMapper) {
        this.orderClient = orderClient;
        this.objectMapper = objectMapper;
    }

    @McpTool(description = "Read the complete after-sale review context and Java policy recommendation", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSaleReviewContext getAfterSaleReviewContext(
            @McpToolParam(description = "After-sale numeric ID") Long afterSaleId
    ) {
        return orderClient.context(afterSaleId);
    }

    @McpTool(description = "Read the current after-sale assistant settings", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSaleAssistantSettingResponse getAfterSaleAssistantSettings() {
        return orderClient.settings();
    }

    @McpTool(description = "Read a bounded batch of pending after-sales not yet automatically reviewed", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSalePendingListResponse getAfterSaleAutomaticPending(
            @McpToolParam(description = "Maximum number of after-sale IDs, from 1 to 20") int limit,
            @McpToolParam(description = "PREVIEW or ALL_AUTO") String mode
    ) {
        return new AfterSalePendingListResponse(orderClient.pendingAutomatic(limit, mode));
    }

    @McpTool(description = "Read automatic after-sale daily counts and pending total", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSaleAutomaticStatisticsResponse getAfterSaleAutomaticStatistics() {
        return orderClient.automaticStatistics();
    }

    @McpTool(description = "Approve or reject an after-sale with review ID and expected version", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = true, openWorldHint = false))
    public AfterSaleReviewResult executeAfterSaleReview(
            @McpToolParam(description = "Review ID") String reviewId,
            @McpToolParam(description = "After-sale numeric ID") Long afterSaleId,
            @McpToolParam(description = "Expected after-sale version") Integer expectedVersion,
            @McpToolParam(description = "APPROVE or REJECT") String decision,
            @McpToolParam(description = "Whether this is an automatic execution") boolean automatic
    ) {
        return orderClient.execute(new AfterSaleReviewExecutionRequest(
                reviewId, afterSaleId, expectedVersion, decision, automatic
        ));
    }

    @McpTool(description = "Read after-sale, refund and completion state for reconciliation", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSaleReviewResult getAfterSaleReviewResult(
            @McpToolParam(description = "After-sale numeric ID") Long afterSaleId
    ) {
        return orderClient.result(afterSaleId);
    }

    @McpTool(description = "Append an after-sale assistant audit record", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, idempotentHint = true, openWorldHint = false))
    public AuditWriteResponse recordAfterSaleReview(
            @McpToolParam(description = "Administrator numeric ID") Long adminId,
            @McpToolParam(description = "Review audit record as JSON") String requestJson
    ) {
        try {
            return orderClient.recordAudit(adminId, objectMapper.readValue(requestJson, AfterSaleReviewAuditRequest.class));
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("审核记录格式不正确", exception);
        }
    }

    @McpTool(description = "Read the persistent audit timeline for one after-sale review", generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false))
    public AfterSaleReviewAuditListResponse getAfterSaleReviewAudit(
            @McpToolParam(description = "Review ID") String reviewId,
            @McpToolParam(description = "Administrator numeric ID") Long adminId
    ) {
        return new AfterSaleReviewAuditListResponse(orderClient.auditRecords(reviewId, adminId));
    }
}
