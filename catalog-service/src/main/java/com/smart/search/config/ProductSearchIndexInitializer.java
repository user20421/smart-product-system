package com.smart.search.config;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import com.smart.product.service.ProductEventService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductSearchIndexInitializer implements ApplicationRunner {

    private final ElasticsearchOperations elasticsearchOperations;
    private final ProductEventService productEventService;

    public ProductSearchIndexInitializer(
            ElasticsearchOperations elasticsearchOperations,
            ProductEventService productEventService
    ) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.productEventService = productEventService;
    }

    @Override
    public void run(ApplicationArguments args) {
        IndexOperations indexOperations = elasticsearchOperations.indexOps(ProductSearchDocument.class);
        if (!indexOperations.exists()) {
            indexOperations.create();
        }
        indexOperations.putMapping(ProductSearchDocument.class);
        productEventService.recordAllProducts();
    }
}
