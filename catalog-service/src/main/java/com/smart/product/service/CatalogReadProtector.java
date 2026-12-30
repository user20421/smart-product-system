package com.smart.product.service;

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.smart.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Component
public class CatalogReadProtector {

    private final Map<String, Semaphore> semaphores = new ConcurrentHashMap<>();

    @Value("${catalog.read.max-concurrent:32}")
    private int maxConcurrent = 32;

    @Value("${catalog.read.acquire-timeout-ms:200}")
    private long acquireTimeoutMs = 200;

    public <T> T execute(String resource, Supplier<T> loader) {
        Semaphore semaphore = semaphores.computeIfAbsent(
                resource,
                ignored -> new Semaphore(maxConcurrent, true)
        );
        acquire(semaphore);
        try (Entry ignored = SphU.entry(resource)) {
            return loader.get();
        } catch (BlockException exception) {
            throw busy();
        } finally {
            semaphore.release();
        }
    }

    private void acquire(Semaphore semaphore) {
        try {
            if (!semaphore.tryAcquire(acquireTimeoutMs, TimeUnit.MILLISECONDS)) {
                throw busy();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw busy();
        }
    }

    private BusinessException busy() {
        return new BusinessException("CATALOG_READ_BUSY", "查询人数较多，请稍后重试", HttpStatus.TOO_MANY_REQUESTS);
    }
}
