package com.smart.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.product.config.ProductRabbitConfig;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
public class ProductOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(ProductOutboxPublisher.class);

    private final ProductOutboxMapper productOutboxMapper;
    private final RabbitTemplate rabbitTemplate;

    public ProductOutboxPublisher(ProductOutboxMapper productOutboxMapper, RabbitTemplate rabbitTemplate) {
        this.productOutboxMapper = productOutboxMapper;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 3000)
    @Transactional(rollbackFor = Exception.class)
    public void publishPending() {
        LocalDateTime now = LocalDateTime.now();
        List<ProductOutboxEntity> pendingEvents = productOutboxMapper.selectList(
                Wrappers.lambdaQuery(ProductOutboxEntity.class)
                        .in(ProductOutboxEntity::getStatus, List.of("PENDING", "RETRY"))
                        .le(ProductOutboxEntity::getNextRetryAt, now)
                        .orderByAsc(ProductOutboxEntity::getCreatedAt)
                        .last("LIMIT 50")
        );

        for (ProductOutboxEntity event : pendingEvents) {
            try {
                rabbitTemplate.convertAndSend(
                        ProductRabbitConfig.EXCHANGE,
                        ProductRabbitConfig.ROUTING_KEY,
                        event.getPayload()
                );
                event.setStatus("PUBLISHED");
                event.setPublishedAt(LocalDateTime.now());
                productOutboxMapper.updateById(event);
            } catch (RuntimeException exception) {
                int retryCount = event.getRetryCount() + 1;
                event.setRetryCount(retryCount);
                event.setStatus("RETRY");
                event.setNextRetryAt(LocalDateTime.now().plusSeconds(Math.min(300, retryCount * 5L)));
                productOutboxMapper.updateById(event);
                log.error("Failed to publish product event {}", event.getEventId(), exception);
            }
        }
    }
}
