package com.smart.search.inspection;

import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.search.infrastructure.elasticsearch.ProductSearchRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.env.Environment;

import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SearchConsistencyServiceTest {

    @Mock
    private ProductSpuMapper productSpuMapper;
    @Mock
    private ProductOutboxMapper productOutboxMapper;
    @Mock
    private ObjectProvider<ProductSearchRepository> repositoryProvider;
    @Mock
    private ProductSearchRepository searchRepository;
    @Mock
    private Environment environment;

    @Test
    void shouldReportCountDifferenceAndPendingEvents() {
        when(environment.getProperty("search.backend", "elasticsearch")).thenReturn("elasticsearch");
        when(productSpuMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(100L);
        when(productOutboxMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(3L);
        when(repositoryProvider.getObject()).thenReturn(searchRepository);
        when(searchRepository.count()).thenReturn(96L);
        SearchConsistencyService service = new SearchConsistencyService(
                productSpuMapper, productOutboxMapper, repositoryProvider, environment
        );

        SearchConsistencyResponse response = service.inspect();

        assertEquals(100, response.mysqlOnShelfCount());
        assertEquals(96, response.elasticsearchDocumentCount());
        assertEquals(4, response.difference());
        assertEquals(3, response.outboxPendingCount());
        assertEquals(0, response.sampleMismatchCount());
    }

    @Test
    void shouldDetectContentMismatchWhenCountsAreEqual() {
        when(environment.getProperty("search.backend", "elasticsearch")).thenReturn("elasticsearch");
        when(productSpuMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(100L);
        when(productOutboxMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(repositoryProvider.getObject()).thenReturn(searchRepository);
        when(searchRepository.count()).thenReturn(100L);
        ProductSpuEntity product = new ProductSpuEntity();
        product.setId(1L);
        product.setSpuNo("SPU-1");
        product.setName("正确商品");
        product.setStatus(ProductStatus.ON_SHELF);
        product.setUpdatedAt(LocalDateTime.now());
        when(productSpuMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(product));
        ProductSearchDocument document = new ProductSearchDocument();
        document.setId(1L);
        document.setSpuNo("SPU-1");
        document.setName("错误商品");
        document.setStatus("ON_SHELF");
        document.setUpdatedAt(product.getUpdatedAt().atZone(ZoneId.systemDefault()).toInstant());
        when(searchRepository.findById(1L)).thenReturn(Optional.of(document));
        SearchConsistencyService service = new SearchConsistencyService(
                productSpuMapper, productOutboxMapper, repositoryProvider, environment
        );

        SearchConsistencyResponse response = service.inspect();

        assertEquals(0, response.difference());
        assertEquals(1, response.sampleCheckedCount());
        assertEquals(1, response.sampleMismatchCount());
        assertEquals("CONTENT_OR_VERSION_MISMATCH", response.sampleMismatches().getFirst().reason());
    }

    @Test
    void shouldDescribeMissingDocumentWithSchemaSafeTimestamp() {
        when(environment.getProperty("search.backend", "elasticsearch")).thenReturn("elasticsearch");
        when(productSpuMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(100L);
        when(productOutboxMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(repositoryProvider.getObject()).thenReturn(searchRepository);
        when(searchRepository.count()).thenReturn(99L);
        ProductSpuEntity product = new ProductSpuEntity();
        product.setId(1L);
        product.setSpuNo("SPU-1");
        product.setName("缺失商品");
        product.setStatus(ProductStatus.ON_SHELF);
        product.setUpdatedAt(LocalDateTime.now());
        when(productSpuMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(product));
        when(searchRepository.findById(1L)).thenReturn(Optional.empty());
        SearchConsistencyService service = new SearchConsistencyService(
                productSpuMapper, productOutboxMapper, repositoryProvider, environment
        );

        SearchConsistencyResponse response = service.inspect();

        assertEquals(1, response.sampleMismatchCount());
        assertEquals("MISSING", response.sampleMismatches().getFirst().reason());
        assertEquals("", response.sampleMismatches().getFirst().elasticsearchUpdatedAt());
    }

    @Test
    void shouldAcceptElasticsearchMillisecondPrecision() {
        when(environment.getProperty("search.backend", "elasticsearch")).thenReturn("elasticsearch");
        when(productSpuMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(100L);
        when(productOutboxMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        when(repositoryProvider.getObject()).thenReturn(searchRepository);
        when(searchRepository.count()).thenReturn(100L);
        ProductSpuEntity product = new ProductSpuEntity();
        product.setId(1L);
        product.setSpuNo("SPU-1");
        product.setName("正确商品");
        product.setStatus(ProductStatus.ON_SHELF);
        product.setUpdatedAt(LocalDateTime.now());
        when(productSpuMapper.selectList(org.mockito.ArgumentMatchers.any())).thenReturn(List.of(product));
        ProductSearchDocument document = new ProductSearchDocument();
        document.setId(1L);
        document.setSpuNo("SPU-1");
        document.setName("正确商品");
        document.setStatus("ON_SHELF");
        document.setUpdatedAt(product.getUpdatedAt().atZone(ZoneId.systemDefault()).toInstant().truncatedTo(ChronoUnit.MILLIS));
        when(searchRepository.findById(1L)).thenReturn(Optional.of(document));
        SearchConsistencyService service = new SearchConsistencyService(
                productSpuMapper, productOutboxMapper, repositoryProvider, environment
        );

        SearchConsistencyResponse response = service.inspect();

        assertEquals(1, response.sampleCheckedCount());
        assertEquals(0, response.sampleMismatchCount());
    }

    @Test
    void shouldNotQueryElasticsearchInMysqlMode() {
        when(environment.getProperty("search.backend", "elasticsearch")).thenReturn("mysql");
        when(productSpuMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(100L);
        when(productOutboxMapper.selectCount(org.mockito.ArgumentMatchers.any())).thenReturn(0L);
        SearchConsistencyService service = new SearchConsistencyService(
                productSpuMapper, productOutboxMapper, repositoryProvider, environment
        );

        SearchConsistencyResponse response = service.inspect();

        assertEquals("mysql", response.backend());
        assertEquals(0, response.difference());
    }
}
