package com.smart.search.config;

import com.smart.product.service.ProductEventService;
import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.ApplicationArguments;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductSearchIndexInitializerTest {

    private ElasticsearchOperations elasticsearchOperations;
    private ProductEventService productEventService;
    private RabbitAdmin rabbitAdmin;
    private IndexOperations indexOperations;
    private RedissonClient redissonClient;
    private RLock lock;

    @BeforeEach
    void setUp() throws InterruptedException {
        elasticsearchOperations = mock(ElasticsearchOperations.class);
        productEventService = mock(ProductEventService.class);
        rabbitAdmin = mock(RabbitAdmin.class);
        indexOperations = mock(IndexOperations.class);
        redissonClient = mock(RedissonClient.class);
        lock = mock(RLock.class);
        when(elasticsearchOperations.indexOps(ProductSearchDocument.class)).thenReturn(indexOperations);
        when(redissonClient.getLock("catalog:product-search:rebuild-lock")).thenReturn(lock);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(true);
        when(lock.isHeldByCurrentThread()).thenReturn(true);
    }

    @Test
    void shouldNotRebuildExistingIndexOnNormalStartup() {
        when(indexOperations.exists()).thenReturn(true);

        initializer(false).run(mock(ApplicationArguments.class));

        verify(rabbitAdmin).initialize();
        verify(indexOperations).putMapping(ProductSearchDocument.class);
        verify(indexOperations, never()).create();
        verify(productEventService, never()).recordAllProducts();
    }

    @Test
    void shouldSeedEventsWhenIndexIsMissing() {
        when(indexOperations.exists()).thenReturn(false);

        initializer(false).run(mock(ApplicationArguments.class));

        verify(indexOperations).create();
        verify(productEventService).recordAllProducts();
    }

    @Test
    void shouldAllowExplicitStartupRebuild() {
        when(indexOperations.exists()).thenReturn(true);

        initializer(true).run(mock(ApplicationArguments.class));

        verify(indexOperations, never()).create();
        verify(productEventService).recordAllProducts();
    }

    @Test
    void shouldAlwaysRebuildForManualRequest() {
        when(indexOperations.exists()).thenReturn(true);
        when(productEventService.recordAllProducts()).thenReturn(12000);

        int count = initializer(false).rebuild();

        assertEquals(12000, count);
        verify(productEventService).recordAllProducts();
    }

    @Test
    void shouldSkipRebuildWhenAnotherInstanceHoldsLock() throws InterruptedException {
        when(indexOperations.exists()).thenReturn(true);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenReturn(false);

        int count = initializer(false).rebuild();

        assertEquals(0, count);
        verify(productEventService, never()).recordAllProducts();
        verify(rabbitAdmin, never()).initialize();
    }

    @Test
    void shouldSkipRebuildWhenLockServiceIsUnavailable() throws InterruptedException {
        when(indexOperations.exists()).thenReturn(true);
        when(lock.tryLock(0, TimeUnit.SECONDS)).thenThrow(
                new org.springframework.data.redis.RedisConnectionFailureException("Redis unavailable")
        );

        int count = initializer(false).rebuild();

        assertEquals(0, count);
        verify(productEventService, never()).recordAllProducts();
        verify(rabbitAdmin, never()).initialize();
    }

    private ProductSearchIndexInitializer initializer(boolean rebuildOnStartup) {
        return new ProductSearchIndexInitializer(
                elasticsearchOperations, productEventService, rabbitAdmin, redissonClient, rebuildOnStartup
        );
    }
}
