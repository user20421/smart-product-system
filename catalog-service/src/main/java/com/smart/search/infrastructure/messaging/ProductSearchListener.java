package com.smart.search.infrastructure.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.config.ProductRabbitConfig;
import com.smart.search.service.ProductSearchService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class ProductSearchListener {

    private final ObjectMapper objectMapper;
    private final StringRedisTemplate redisTemplate;
    private final ProductSearchService productSearchService;

    public ProductSearchListener(
            ObjectMapper objectMapper,
            StringRedisTemplate redisTemplate,
            ProductSearchService productSearchService
    ) {
        this.objectMapper = objectMapper;
        this.redisTemplate = redisTemplate;
        this.productSearchService = productSearchService;
    }

    @RabbitListener(queues = ProductRabbitConfig.QUEUE)
    public void onProductEvent(String payload) throws JsonProcessingException {
        ProductEventMessage event = objectMapper.readValue(payload, ProductEventMessage.class);
        if (!"PRODUCT_UPSERT".equals(event.eventType())) {
            return;
        }
        String consumptionKey = "search:consumed:" + event.eventId();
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
