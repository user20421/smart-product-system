package com.smart.product.service;

import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRule;
import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.smart.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void shouldLimitConcurrentReadsWithoutSentinelRules() throws Exception {
        ReflectionTestUtils.setField(protector, "maxConcurrent", 1);
        ReflectionTestUtils.setField(protector, "acquireTimeoutMs", 0L);
        String resource = "catalog:test:concurrency";
        CountDownLatch entered = new CountDownLatch(1);
        CompletableFuture<String> release = new CompletableFuture<>();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<String> first = executor.submit(() -> protector.execute(resource, () -> {
                entered.countDown();
                return release.join();
            }));
            assertTrue(entered.await(5, TimeUnit.SECONDS));

            BusinessException blocked = assertThrows(
                    BusinessException.class,
                    () -> protector.execute(resource, () -> "second")
            );
            assertEquals("CATALOG_READ_BUSY", blocked.getCode());

            release.complete("first");
            assertEquals("first", first.get(5, TimeUnit.SECONDS));
            assertEquals("after", protector.execute(resource, () -> "after"));
        } finally {
            release.complete("interrupted");
            executor.shutdownNow();
        }
    }
}
