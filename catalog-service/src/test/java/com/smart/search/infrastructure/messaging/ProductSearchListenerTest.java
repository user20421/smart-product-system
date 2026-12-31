package com.smart.search.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.search.service.ElasticsearchProductSearchService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductSearchListenerTest {

    private static final String EVENT_ID = "event-1";
    private static final String CONSUMPTION_KEY = "search:consumed:" + EVENT_ID;
    private static final String PAYLOAD = """
            {
              "eventId": "event-1",
              "eventType": "PRODUCT_UPSERT",
              "aggregateId": "1",
              "product": {
                "id": 1,
                "status": "ON_SHELF",
                "updatedAt": "2026-12-27T01:00:00Z",
                "skus": []
              }
            }
            """;

    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ElasticsearchProductSearchService productSearchService;
    private ProductSearchListener listener;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        productSearchService = mock(ElasticsearchProductSearchService.class);
        listener = new ProductSearchListener(
                new ObjectMapper().findAndRegisterModules(), redisTemplate, productSearchService, "search:consumed:"
        );
        when(redisTemplate.hasKey(CONSUMPTION_KEY)).thenReturn(false);
    }

    @Test
    void shouldNotMarkConsumedWhenIndexFails() {
        doThrow(new IllegalStateException("ES unavailable")).when(productSearchService).upsert(any());

        assertThrows(IllegalStateException.class, () -> listener.onProductEvent(PAYLOAD));

        verify(redisTemplate, never()).opsForValue();
    }

    @Test
    void shouldMarkConsumedAfterSuccessfulIndex() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        doNothing().when(productSearchService).upsert(any());

        listener.onProductEvent(PAYLOAD);

        verify(valueOperations).setIfAbsent(CONSUMPTION_KEY, "1", Duration.ofDays(7));
    }

    @Test
    void shouldRetryIndexOperationWhenConsumptionMarkerFails() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        doThrow(new org.springframework.data.redis.RedisConnectionFailureException("Redis unavailable"))
                .doReturn(true)
                .when(valueOperations).setIfAbsent(CONSUMPTION_KEY, "1", Duration.ofDays(7));

        org.junit.jupiter.api.Assertions.assertThrows(
                org.springframework.data.redis.RedisConnectionFailureException.class,
                () -> listener.onProductEvent(PAYLOAD)
        );
        listener.onProductEvent(PAYLOAD);

        verify(productSearchService, org.mockito.Mockito.times(2)).upsert(any());
    }
}
