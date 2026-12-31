package com.smart.search.config;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import com.smart.product.service.ProductEventService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductSearchIndexInitializer implements ApplicationRunner {

    private final ElasticsearchOperations elasticsearchOperations;
    private final ProductEventService productEventService;
    private final RabbitAdmin rabbitAdmin;

    public ProductSearchIndexInitializer(
            ElasticsearchOperations elasticsearchOperations,
            ProductEventService productEventService,
            RabbitAdmin rabbitAdmin
    ) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.productEventService = productEventService;
        this.rabbitAdmin = rabbitAdmin;
    }

    @Override
    public void run(ApplicationArguments args) {
        rebuild();
    }

    public int rebuild() {
        rabbitAdmin.initialize();
        IndexOperations indexOperations = elasticsearchOperations.indexOps(ProductSearchDocument.class);
        if (!indexOperations.exists()) {
            indexOperations.create();
        }
        indexOperations.putMapping(ProductSearchDocument.class);
        return productEventService.recordAllProducts();
    }
}
