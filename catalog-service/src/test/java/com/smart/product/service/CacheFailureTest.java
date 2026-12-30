package com.smart.product.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.promotion.service.PromotionCacheService;
import org.junit.jupiter.api.Test;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.TaskScheduler;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CacheFailureTest {

    @Test
    void shouldLoadPublicCatalogWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = unavailableRedis();
        PublicCatalogCacheService service = new PublicCatalogCacheService(
                redisTemplate, new ObjectMapper(), new CatalogReadProtector(), mock(TaskScheduler.class), "test:"
        );
        List<BrandResponse> expected = List.of();

        assertSame(expected, service.brands(() -> expected));
    }

    @Test
    void shouldLoadPromotionWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = unavailableRedis();
        RedissonClient redissonClient = mock(RedissonClient.class);
        when(redissonClient.getLock(anyString())).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        PromotionCacheService service = new PromotionCacheService(
                redisTemplate, redissonClient, new ObjectMapper(), new CatalogReadProtector(), "test:"
        );
        LocalDateTime startAt = LocalDateTime.of(2026, 12, 30, 12, 0);
        PromotionWindowResponse expected = new PromotionWindowResponse(startAt, startAt.plusMinutes(30), List.of());

        assertSame(expected, service.get(startAt, () -> expected));
    }

    @Test
    void shouldRetryFailedPublicCacheEvictionUntilRecovery() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        TaskScheduler taskScheduler = mock(TaskScheduler.class);
        when(redisTemplate.delete(anyCollection()))
                .thenThrow(new RedisConnectionFailureException("Redis unavailable"))
                .thenReturn(2L);
        doAnswer(invocation -> {
            invocation.getArgument(0, Runnable.class).run();
            return null;
        }).when(taskScheduler).schedule(any(Runnable.class), any(Instant.class));
        PublicCatalogCacheService service = new PublicCatalogCacheService(
                redisTemplate, new ObjectMapper(), new CatalogReadProtector(), taskScheduler, "test:"
        );

        service.evictAfterCommit();

        verify(redisTemplate, times(2)).delete(anyCollection());
    }

    private StringRedisTemplate unavailableRedis() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
        return redisTemplate;
    }
}
