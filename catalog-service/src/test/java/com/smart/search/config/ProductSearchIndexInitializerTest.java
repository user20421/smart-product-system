package com.smart.search.config;

import com.smart.product.service.ProductEventService;
import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.boot.ApplicationArguments;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;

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

    @BeforeEach
    void setUp() {
        elasticsearchOperations = mock(ElasticsearchOperations.class);
        productEventService = mock(ProductEventService.class);
        rabbitAdmin = mock(RabbitAdmin.class);
        indexOperations = mock(IndexOperations.class);
        when(elasticsearchOperations.indexOps(ProductSearchDocument.class)).thenReturn(indexOperations);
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

    private ProductSearchIndexInitializer initializer(boolean rebuildOnStartup) {
        return new ProductSearchIndexInitializer(
                elasticsearchOperations, productEventService, rabbitAdmin, rebuildOnStartup
        );
    }
}
