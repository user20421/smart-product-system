package com.smart.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.promotion.service.PromotionCacheService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CacheFailureTest {

    @Test
    void shouldLoadPublicCatalogWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = unavailableRedis();
        PublicCatalogCacheService service = new PublicCatalogCacheService(
                redisTemplate, new ObjectMapper(), new CatalogReadProtector(), "test:"
        );
        List<BrandResponse> expected = List.of();

        assertSame(expected, service.brands(() -> expected));
    }

    @Test
    void shouldLoadPromotionWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = unavailableRedis();
        PromotionCacheService service = new PromotionCacheService(
                redisTemplate, new ObjectMapper(), new CatalogReadProtector(), "test:"
        );
        LocalDateTime startAt = LocalDateTime.of(2026, 12, 30, 12, 0);
        PromotionWindowResponse expected = new PromotionWindowResponse(startAt, startAt.plusMinutes(30), List.of());

        assertSame(expected, service.get(startAt, () -> expected));
    }

    private StringRedisTemplate unavailableRedis() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        return redisTemplate;
    }
}
