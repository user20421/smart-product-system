package com.smart.product.service;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.smart.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CatalogReadProtectorTest {

    private final CatalogReadProtector protector = new CatalogReadProtector();

    @AfterEach
    void clearRules() {
        FlowRuleManager.loadRules(List.of());
    }

    @Test
    void shouldBlockExcessReadsAndRecoverAfterRuleRemoval() {
        String resource = "catalog:test:unit";
        FlowRule rule = new FlowRule();
        rule.setResource(resource);
        rule.setGrade(RuleConstant.FLOW_GRADE_QPS);
        rule.setCount(1);
        FlowRuleManager.loadRules(List.of(rule));
        AtomicInteger loads = new AtomicInteger();

        assertEquals("ok", protector.execute(resource, () -> {
            loads.incrementAndGet();
            return "ok";
        }));
        BusinessException blocked = assertThrows(BusinessException.class, () -> protector.execute(resource, () -> {
            loads.incrementAndGet();
            return "blocked";
        }));

        assertEquals("CATALOG_READ_BUSY", blocked.getCode());
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, blocked.getStatus());
        assertEquals(1, loads.get());
        FlowRuleManager.loadRules(List.of());
        assertDoesNotThrow(() -> protector.execute(resource, () -> "recovered"));
    }
}
