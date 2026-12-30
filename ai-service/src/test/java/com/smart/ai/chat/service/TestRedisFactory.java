package com.smart.ai.chat.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public final class TestRedisFactory {

    private TestRedisFactory() {
    }

    @SuppressWarnings("unchecked")
    public static StringRedisTemplate create() {
        Map<String, String> values = new ConcurrentHashMap<>();
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class, org.mockito.Mockito.withSettings().lenient());
        ValueOperations<String, String> operations = mock(ValueOperations.class, org.mockito.Mockito.withSettings().lenient());
        when(redisTemplate.opsForValue()).thenReturn(operations);
        when(operations.get(anyString())).thenAnswer(invocation -> values.get(invocation.getArgument(0)));
        doAnswer(invocation -> {
            values.put(invocation.getArgument(0), invocation.getArgument(1));
            return null;
        }).when(operations).set(anyString(), anyString(), org.mockito.ArgumentMatchers.any(Duration.class));
        when(redisTemplate.delete(anyString())).thenAnswer(invocation -> values.remove(invocation.getArgument(0)) != null);
        return redisTemplate;
    }
}
