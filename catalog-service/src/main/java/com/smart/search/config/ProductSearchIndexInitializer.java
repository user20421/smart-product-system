package com.smart.search.config;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import com.smart.product.service.ProductEventService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductSearchIndexInitializer implements ApplicationRunner {

    private final ElasticsearchOperations elasticsearchOperations;
    private final ProductEventService productEventService;
    private final RabbitAdmin rabbitAdmin;
    private final boolean rebuildOnStartup;

    public ProductSearchIndexInitializer(
            ElasticsearchOperations elasticsearchOperations,
            ProductEventService productEventService,
            RabbitAdmin rabbitAdmin,
            @Value("${search.rebuild-on-startup:false}") boolean rebuildOnStartup
    ) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.productEventService = productEventService;
        this.rabbitAdmin = rabbitAdmin;
        this.rebuildOnStartup = rebuildOnStartup;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean indexExists = prepareIndex();
        if (rebuildOnStartup || !indexExists) {
            productEventService.recordAllProducts();
        }
    }

    public int rebuild() {
        prepareIndex();
        return productEventService.recordAllProducts();
    }

    private boolean prepareIndex() {
        rabbitAdmin.initialize();
        IndexOperations indexOperations = elasticsearchOperations.indexOps(ProductSearchDocument.class);
        boolean indexExists = indexOperations.exists();
        if (!indexExists) {
            indexOperations.create();
        }
        indexOperations.putMapping(ProductSearchDocument.class);
        return indexExists;
    }
}
