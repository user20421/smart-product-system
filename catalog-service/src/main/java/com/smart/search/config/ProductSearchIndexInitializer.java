package com.smart.search.config;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.IndexOperations;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import com.smart.product.service.ProductEventService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductSearchIndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductSearchIndexInitializer.class);
    private static final String REBUILD_LOCK_KEY = "catalog:product-search:rebuild-lock";

    private final ElasticsearchOperations elasticsearchOperations;
    private final ProductEventService productEventService;
    private final RabbitAdmin rabbitAdmin;
    private final RedissonClient redissonClient;
    private final boolean rebuildOnStartup;

    public ProductSearchIndexInitializer(
            ElasticsearchOperations elasticsearchOperations,
            ProductEventService productEventService,
            RabbitAdmin rabbitAdmin,
            RedissonClient redissonClient,
            @Value("${search.rebuild-on-startup:false}") boolean rebuildOnStartup
    ) {
        this.elasticsearchOperations = elasticsearchOperations;
        this.productEventService = productEventService;
        this.rabbitAdmin = rabbitAdmin;
        this.redissonClient = redissonClient;
        this.rebuildOnStartup = rebuildOnStartup;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean indexExists = prepareIndex();
        if (rebuildOnStartup || !indexExists) {
            rebuildWithLock(false);
        }
    }

    public int rebuild() {
        return rebuildWithLock(true);
    }

    private int rebuildWithLock(boolean prepare) {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(REBUILD_LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return 0;
        } catch (RuntimeException exception) {
            log.warn("Product index rebuild lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return 0;
        }
        if (!locked) {
            log.info("Product index rebuild is already running on another instance");
            return 0;
        }
        try {
            if (prepare) {
                prepareIndex();
            }
            return productEventService.recordAllProducts();
        } finally {
            unlockSafely(lock);
        }
    }

    private void unlockSafely(RLock lock) {
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (RuntimeException exception) {
            log.warn("Product index rebuild unlock failed: {}", exception.getClass().getSimpleName());
        }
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
