package com.smart.search.service;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.elasticsearch.VersionConflictException;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ElasticsearchProductSearchServiceTest {

    private ProductSearchRepository repository;
    private ElasticsearchProductSearchService service;

    @BeforeEach
    void setUp() {
        repository = mock(ProductSearchRepository.class);
        service = new ElasticsearchProductSearchService(repository, mock(ElasticsearchOperations.class));
    }

    @Test
    void shouldUseProductUpdateTimeAsExternalVersion() {
        Instant updatedAt = Instant.parse("2026-12-27T01:00:00Z");

        service.upsert(product("新商品", updatedAt));

        ArgumentCaptor<ProductSearchDocument> captor = ArgumentCaptor.forClass(ProductSearchDocument.class);
        verify(repository).save(captor.capture());
        long expectedVersion = updatedAt.getEpochSecond() * 1_000_000L + updatedAt.getNano() / 1_000;
        assertEquals(expectedVersion, captor.getValue().getVersion());
        assertEquals("新商品", captor.getValue().getName());
    }

    @Test
    void shouldIgnoreVersionConflictInsteadOfFailingConsumption() {
        doThrow(new VersionConflictException("old version")).when(repository).save(any());
        when(repository.findById(1L)).thenReturn(Optional.of(new ProductSearchDocument()));

        assertDoesNotThrow(() -> service.upsert(product("旧商品", Instant.parse("2026-12-26T01:00:00Z"))));

        verify(repository).save(any());
    }

    @Test
    void shouldRestoreMissingDocumentAfterDeleteVersionConflict() {
        Instant updatedAt = Instant.parse("2026-12-26T01:00:00Z");
        doThrow(new VersionConflictException("deleted version"))
                .doAnswer(invocation -> invocation.getArgument(0))
                .when(repository).save(any());
        when(repository.findById(1L)).thenReturn(Optional.empty());

        service.upsert(product("恢复商品", updatedAt));

        ArgumentCaptor<ProductSearchDocument> captor = ArgumentCaptor.forClass(ProductSearchDocument.class);
        verify(repository, times(2)).save(captor.capture());
        long eventVersion = updatedAt.getEpochSecond() * 1_000_000L + updatedAt.getNano() / 1_000;
        assertEquals(eventVersion + 1, captor.getValue().getVersion());
        assertEquals("恢复商品", captor.getValue().getName());
    }

    @Test
    void shouldNotDeleteDocumentWithNewerUpdateTime() {
        ProductSearchDocument document = new ProductSearchDocument();
        document.setId(1L);
        document.setUpdatedAt(Instant.parse("2026-12-27T01:00:00Z"));
        when(repository.findById(1L)).thenReturn(Optional.of(document));

        service.delete(1L, Instant.parse("2026-12-26T01:00:00Z"));

        verify(repository, never()).delete(document);
    }

    private ProductEventMessage.ProductPayload product(String name, Instant updatedAt) {
        ProductEventMessage.SkuPayload sku = new ProductEventMessage.SkuPayload(
                10L,
                "SKU-1",
                name + " 默认规格",
                new BigDecimal("99.00"),
                new BigDecimal("129.00"),
                "",
                "",
                "ENABLED",
                List.of()
        );
        return new ProductEventMessage.ProductPayload(
                1L,
                "SPU-1",
                name,
                "测试商品",
                "",
                1L,
                "测试分类",
                List.of(1L),
                1L,
                "测试品牌",
                "ON_SHELF",
                updatedAt,
                updatedAt,
                List.of(sku)
        );
    }
}
