package com.smart.product.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.mapper.ProductSpuMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import com.smart.product.infrastructure.po.ProductSpuEntity;
import com.smart.search.infrastructure.messaging.ProductEventMessage;
import com.smart.search.service.ProductSearchCountService;
import com.smart.promotion.service.PromotionService;
import org.springframework.beans.factory.annotation.Value;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class ProductEventService {

    private final ProductOutboxMapper productOutboxMapper;
    private final ProductSpuMapper productSpuMapper;
    private final ProductPayloadFactory productPayloadFactory;
    private final ObjectMapper objectMapper;
    private final String searchBackend;
    private final PromotionService promotionService;
    private final ProductSearchCountService productSearchCountService;

    @Value("${search.rebuild-batch-size:500}")
    private int rebuildBatchSize = 500;

    public ProductEventService(
            ProductOutboxMapper productOutboxMapper,
            ProductSpuMapper productSpuMapper,
            ProductPayloadFactory productPayloadFactory,
            ObjectMapper objectMapper,
            @Value("${search.backend:mysql}") String searchBackend,
            PromotionService promotionService,
            ProductSearchCountService productSearchCountService
    ) {
        this.productOutboxMapper = productOutboxMapper;
        this.productSpuMapper = productSpuMapper;
        this.productPayloadFactory = productPayloadFactory;
        this.objectMapper = objectMapper;
        this.searchBackend = searchBackend;
        this.promotionService = promotionService;
        this.productSearchCountService = productSearchCountService;
    }

    @Transactional(propagation = Propagation.REQUIRED, rollbackFor = Exception.class)
    public void recordProductUpsert(Long productId) {
        evictCachesAfterCommit();
        if (!isElasticsearch()) {
            return;
        }
        recordProductEvent(productId, productPayloadFactory.getProduct(productId));
    }

    private void recordProductEvent(Long productId, ProductEventMessage.ProductPayload product) {
        String eventId = UUID.randomUUID().toString();
        ProductEventMessage event = new ProductEventMessage(
                eventId,
                "PRODUCT_UPSERT",
                String.valueOf(productId),
                Instant.now(),
                product
        );

        ProductOutboxEntity outbox = new ProductOutboxEntity();
        outbox.setEventId(eventId);
        outbox.setEventType(event.eventType());
        outbox.setAggregateId(event.aggregateId());
        outbox.setPayload(serialize(event));
        outbox.setStatus("PENDING");
        outbox.setRetryCount(0);
        outbox.setNextRetryAt(LocalDateTime.now());
        outbox.setCreatedAt(LocalDateTime.now());
        outbox.setVersion(0);
        productOutboxMapper.insert(outbox);
    }

    @Transactional(rollbackFor = Exception.class)
    public int recordAllProducts() {
        if (!isElasticsearch()) {
            return 0;
        }
        evictCaches();
        int recorded = 0;
        long lastId = 0;
        while (true) {
            List<ProductSpuEntity> products = productSpuMapper.selectList(
                    Wrappers.lambdaQuery(ProductSpuEntity.class)
                            .gt(ProductSpuEntity::getId, lastId)
                            .orderByAsc(ProductSpuEntity::getId)
                            .last("LIMIT " + Math.max(1, rebuildBatchSize))
            );
            if (products.isEmpty()) {
                return recorded;
            }
            for (ProductEventMessage.ProductPayload product : productPayloadFactory.getProducts(products)) {
                recordProductEvent(product.id(), product);
                recorded++;
            }
            lastId = products.get(products.size() - 1).getId();
        }
    }

    private void evictCachesAfterCommit() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    evictCaches();
                }
            });
        } else {
            evictCaches();
        }
    }

    private void evictCaches() {
        promotionService.evictCurrentWindow();
        productSearchCountService.evict();
    }

    private String serialize(ProductEventMessage event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("商品事件序列化失败", exception);
        }
    }

    private boolean isElasticsearch() {
        return "elasticsearch".equalsIgnoreCase(searchBackend);
    }
}
