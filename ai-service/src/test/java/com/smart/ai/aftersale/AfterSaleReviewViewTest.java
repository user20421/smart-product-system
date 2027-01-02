package com.smart.ai.aftersale;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AfterSaleReviewViewTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void shouldPreservePolicyRulesFromAgentResponse() throws Exception {
        AfterSaleReviewView view = objectMapper.readValue("""
                {
                  "reviewId": "R1",
                  "rules": {
                    "recommendation": "REJECT",
                    "reason": "申请已超过售后期限",
                    "ruleCodes": ["AFTER_SALE_EXPIRED"]
                  }
                }
                """, AfterSaleReviewView.class);

        assertEquals("申请已超过售后期限", view.rules().get("reason"));
        assertEquals(List.of("AFTER_SALE_EXPIRED"), view.rules().get("ruleCodes"));
    }
}
