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
