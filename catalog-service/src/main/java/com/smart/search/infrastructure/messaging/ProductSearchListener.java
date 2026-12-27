package com.smart.search.infrastructure.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.config.ProductRabbitConfig;
import com.smart.search.service.ElasticsearchProductSearchService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductSearchListener {

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;
    private final ElasticsearchProductSearchService productSearchService;
    private final String consumptionKeyPrefix;

    public ProductSearchListener(
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate,
            ElasticsearchProductSearchService productSearchService,
            @Value("${search.consumption-key-prefix:search:consumed:}") String consumptionKeyPrefix
    ) {
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
        this.productSearchService = productSearchService;
        this.consumptionKeyPrefix = consumptionKeyPrefix;
    }

    @RabbitListener(queues = ProductRabbitConfig.QUEUE)
    public void onProductEvent(String payload) throws JsonProcessingException {
        ProductEventMessage event = objectMapper.readValue(payload, ProductEventMessage.class);
        if (!"PRODUCT_UPSERT".equals(event.eventType())) {
            return;
        }
        String consumptionKey = consumptionKeyPrefix + event.eventId();
        if (Boolean.TRUE.equals(redisTemplate.hasKey(consumptionKey))) {
            return;
        }

        if ("ON_SHELF".equals(event.product().status())) {
            productSearchService.upsert(event.product());
        } else {
            productSearchService.delete(Long.valueOf(event.aggregateId()), event.product().updatedAt());
        }
        redisTemplate.opsForValue().setIfAbsent(consumptionKey, "1", Duration.ofDays(7));
    }
}
