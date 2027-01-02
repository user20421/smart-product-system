package com.smart.ai.aftersale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Map;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class AfterSaleAssistantToolsTest {

    @Mock
    private OrderAssistantClient orderClient;

    @Test
    void shouldForwardAllToolsToOrderService() throws Exception {
        AfterSaleAssistantTools tools = new AfterSaleAssistantTools(orderClient, new ObjectMapper());
        AfterSaleReviewExecutionRequest execution = new AfterSaleReviewExecutionRequest("R1", 2L, 0, "APPROVE", false);
        AfterSaleReviewAuditRequest audit = new AfterSaleReviewAuditRequest(
                "R1", 2L, 0, "ALL_AUTO", "SUCCEEDED", "APPROVE", "完成",
                Map.of(), Map.of(), Map.of(), Map.of(), ""
        );

        tools.getAfterSaleReviewContext(2L);
        tools.getAfterSaleAssistantSettings();
        tools.getAfterSaleAutomaticPending(2, "ALL_AUTO");
        tools.getAfterSaleAutomaticStatistics();
        tools.executeAfterSaleReview("R1", 2L, 0, "APPROVE", false);
        tools.getAfterSaleReviewResult(2L);
        tools.recordAfterSaleReview(1L, new ObjectMapper().writeValueAsString(audit));
        tools.getAfterSaleReviewAudit("R1", 1L);

        verify(orderClient).context(2L);
        verify(orderClient).settings();
        verify(orderClient).pendingAutomatic(2, "ALL_AUTO");
        verify(orderClient).automaticStatistics();
        verify(orderClient).execute(execution);
        verify(orderClient).result(2L);
        verify(orderClient).recordAudit(1L, audit);
        verify(orderClient).auditRecords("R1", 1L);
    }
}
