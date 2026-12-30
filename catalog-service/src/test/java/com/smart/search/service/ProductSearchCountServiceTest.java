package com.smart.search.service;

import com.smart.search.domain.StorefrontProductQuery;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductSearchCountServiceTest {

    @Test
    void shouldReuseCountAndInvalidateItByVersion() {
        Map<String, String> values = new HashMap<>();
        StringRedisTemplate redisTemplate = redis(values);
        ProductSearchCountService service = new ProductSearchCountService(redisTemplate, "test:");
        AtomicLong loads = new AtomicLong();
        StorefrontProductQuery query = query("手机");

        assertEquals(1, service.count(query, () -> loads.incrementAndGet()));
        assertEquals(1, service.count(query, () -> loads.incrementAndGet()));
        assertEquals(1, loads.get());

        service.evict();
        assertEquals(2, service.count(query, () -> loads.incrementAndGet()));
        assertEquals(2, loads.get());
        assertEquals(3, service.count(query("电脑"), () -> loads.incrementAndGet()));
    }

    @Test
    void shouldQueryMysqlWhenRedisIsUnavailable() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        doAnswer(invocation -> {
            throw new RedisConnectionFailureException("down");
        }).when(operations).set(anyString(), anyString(), any(Duration.class));
        when(operations.increment(anyString())).thenThrow(new RedisConnectionFailureException("down"));
        ProductSearchCountService service = new ProductSearchCountService(redisTemplate, "test:");

        assertEquals(42, service.count(query("手机"), () -> 42));
        service.evict();
    }

    @SuppressWarnings("unchecked")
    private StringRedisTemplate redis(Map<String, String> values) {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> operations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get(anyString())).thenAnswer(invocation -> values.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            values.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(operations).set(anyString(), anyString(), any(Duration.class));
        when(operations.increment(anyString())).thenAnswer(invocation -> {
            String key = invocation.getArgument(0);
            long next = Long.parseLong(values.getOrDefault(key, "0")) + 1;
            values.put(key, String.valueOf(next));
            return next;
        });
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(true);
        return redisTemplate;
    }

    private StorefrontProductQuery query(String keyword) {
        return new StorefrontProductQuery(keyword, null, null, null, null, null, null, 0, 10, null, null);
    }
}
