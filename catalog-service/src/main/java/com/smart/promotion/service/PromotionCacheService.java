package com.smart.promotion.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.service.CatalogReadProtector;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

@Service
public class PromotionCacheService {

    private static final Logger log = LoggerFactory.getLogger(PromotionCacheService.class);
    private static final DateTimeFormatter KEY_TIME = DateTimeFormatter.ofPattern("yyyyMMddHHmm");
    private static final DefaultRedisScript<Long> UNLOCK_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class
    );

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final CatalogReadProtector readProtector;
    private final String cachePrefix;

    public PromotionCacheService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            CatalogReadProtector readProtector,
            @Value("${promotion.cache-prefix:promotion:window:}") String cachePrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.readProtector = readProtector;
        this.cachePrefix = cachePrefix;
    }

    public PromotionWindowResponse get(LocalDateTime startAt, Supplier<PromotionWindowResponse> loader) {
        String key = cachePrefix + KEY_TIME.format(startAt);
        PromotionWindowResponse cached = read(key);
        if (cached != null) {
            return cached;
        }
        String lockKey = key + ":lock";
        String token = UUID.randomUUID().toString();
        boolean locked;
        try {
            locked = Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(lockKey, token, Duration.ofSeconds(2)));
        } catch (RuntimeException exception) {
            log.warn("Promotion cache lock is unavailable: {}", exception.getClass().getSimpleName());
            return load(loader);
        }
        if (locked) {
            try {
                PromotionWindowResponse response = load(loader);
                write(key, response, startAt);
                return response;
            } finally {
                try {
                    redisTemplate.execute(UNLOCK_SCRIPT, List.of(lockKey), token);
                } catch (RuntimeException exception) {
                    log.warn("Promotion cache unlock failed: {}", exception.getClass().getSimpleName());
                }
            }
        }
        for (int attempt = 0; attempt < 20; attempt++) {
            sleep();
            cached = read(key);
            if (cached != null) {
                return cached;
            }
        }
        PromotionWindowResponse response = load(loader);
        write(key, response, startAt);
        return response;
    }

    public void evict(LocalDateTime startAt) {
        try {
            redisTemplate.delete(cachePrefix + KEY_TIME.format(startAt));
        } catch (RuntimeException exception) {
            log.warn("Promotion cache eviction failed: {}", exception.getClass().getSimpleName());
        }
    }

    private PromotionWindowResponse read(String key) {
        try {
            String json = redisTemplate.opsForValue().get(key);
            return json == null ? null : objectMapper.readValue(json, PromotionWindowResponse.class);
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Promotion cache read failed: {}", exception.getClass().getSimpleName());
            return null;
        }
    }

    private PromotionWindowResponse load(Supplier<PromotionWindowResponse> loader) {
        return readProtector.execute("catalog:mysql:promotion", loader);
    }

    private void write(String key, PromotionWindowResponse response, LocalDateTime startAt) {
        try {
            long remaining = Math.max(1, Duration.between(LocalDateTime.now(), startAt.plusMinutes(30)).getSeconds());
            long baseSeconds = response.products().isEmpty() ? 5 : 10;
            long jitterMillis = ThreadLocalRandom.current().nextLong(0, 3000);
            Duration ttl = Duration.ofSeconds(Math.min(baseSeconds, remaining)).plusMillis(jitterMillis);
            redisTemplate.opsForValue().set(key, objectMapper.writeValueAsString(response), ttl);
        } catch (RuntimeException | JsonProcessingException exception) {
            log.warn("Promotion cache update failed: {}", exception.getClass().getSimpleName());
        }
    }

    private void sleep() {
        try {
            Thread.sleep(25);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待抢购活动缓存重建时被中断", exception);
        }
    }
}
