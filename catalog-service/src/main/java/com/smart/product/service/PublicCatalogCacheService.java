package com.smart.product.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.product.controller.admin.response.CategoryResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Service
public class PublicCatalogCacheService {

    private static final Logger log = LoggerFactory.getLogger(PublicCatalogCacheService.class);
    private static final String BRANDS_KEY = "brands";
    private static final String CATEGORIES_KEY = "categories";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final CatalogReadProtector readProtector;
    private final String cachePrefix;

    public PublicCatalogCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            CatalogReadProtector readProtector,
            @Value("${catalog.public-cache-prefix:catalog:public:}") String cachePrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.readProtector = readProtector;
        this.cachePrefix = cachePrefix;
    }

    public List<BrandResponse> brands(Supplier<List<BrandResponse>> loader) {
        List<BrandResponse> cached = read(cachePrefix + BRANDS_KEY, new TypeReference<>() {
        });
        if (cached != null) {
            return cached;
        }
        List<BrandResponse> result = load(loader);
        write(cachePrefix + BRANDS_KEY, result);
        return result;
    }

    public List<CategoryResponse> categories(Supplier<List<CategoryResponse>> loader) {
        List<CategoryResponse> cached = read(cachePrefix + CATEGORIES_KEY, new TypeReference<>() {
        });
        if (cached != null) {
            return cached;
        }
        List<CategoryResponse> result = load(loader);
        write(cachePrefix + CATEGORIES_KEY, result);
        return result;
    }

    public void evictAfterCommit() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evict();
                }
            });
        } else {
            evict();
        }
    }

    private <T> T load(Supplier<T> loader) {
        return readProtector.execute("catalog:mysql:public", loader);
    }

    private <T> T read(String key, TypeReference<T> type) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            return json == null ? null : objectMapper.readValue(json, type);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("Public catalog cache is unavailable: {}", exception.getClass().getSimpleName());
            return null;
        }
    }

    private void write(String key, Object value) {
        try {
            Duration ttl = Duration.ofMinutes(30).plusSeconds(ThreadLocalRandom.current().nextLong(60));
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(value), ttl);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("Public catalog cache update failed: {}", exception.getClass().getSimpleName());
        }
    }

    private void evict() {
        try {
            redisTemplate.delete(List.of(cachePrefix + BRANDS_KEY, cachePrefix + CATEGORIES_KEY));
        } catch (RuntimeException exception) {
            log.warn("Public catalog cache eviction failed: {}", exception.getClass().getSimpleName());
        }
    }
}
