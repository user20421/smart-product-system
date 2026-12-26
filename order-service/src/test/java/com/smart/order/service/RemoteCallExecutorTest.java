package com.smart.order.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.alibaba.csp.sentinel.slots.block.degrade.DegradeException;
import com.smart.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.circuitbreaker.NoFallbackAvailableException;
import org.springframework.http.HttpStatus;

import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RemoteCallExecutorTest {

    private final RemoteCallExecutor executor = new RemoteCallExecutor(new ObjectMapper());

    @Test
    void shouldMapMissingFallbackToServiceUnavailable() {
        BusinessException exception = assertThrows(BusinessException.class, () -> executor.run(() -> {
            throw new NoFallbackAvailableException("unavailable", new RuntimeException("down"));
        }, "商品服务"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
        assertEquals("REMOTE_SERVICE_UNAVAILABLE", exception.getCode());
    }

    @Test
    void shouldMapTimeoutToGatewayTimeout() {
        BusinessException exception = assertThrows(BusinessException.class, () -> executor.run(() -> {
            throw new NoFallbackAvailableException("timeout", new TimeoutException("timeout"));
        }, "商品服务"));

        assertEquals(HttpStatus.GATEWAY_TIMEOUT, exception.getStatus());
        assertEquals("REMOTE_TIMEOUT", exception.getCode());
    }

    @Test
    void shouldMapSentinelBlockToCircuitOpen() {
        BusinessException exception = assertThrows(BusinessException.class, () -> executor.run(() -> {
            throw new NoFallbackAvailableException("blocked", new DegradeException("inventory-service"));
        }, "库存服务"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
        assertEquals("CIRCUIT_BREAKER_OPEN", exception.getCode());
    }
}
