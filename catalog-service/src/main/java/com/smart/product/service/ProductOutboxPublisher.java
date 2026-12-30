package com.smart.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.product.config.ProductRabbitConfig;
import com.smart.product.infrastructure.mapper.ProductOutboxMapper;
import com.smart.product.infrastructure.po.ProductOutboxEntity;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(name = "search.backend", havingValue = "elasticsearch")
public class ProductOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(ProductOutboxPublisher.class);
    private static final String LOCK_KEY = "catalog:product-outbox:lock";

    private final ProductOutboxMapper productOutboxMapper;
    private final RabbitTemplate rabbitTemplate;
    private final RedissonClient redissonClient;

    @Value("${search.outbox.batch-size:500}")
    private int batchSize = 500;

    public ProductOutboxPublisher(
            ProductOutboxMapper productOutboxMapper,
            RabbitTemplate rabbitTemplate,
            RedissonClient redissonClient
    ) {
        this.productOutboxMapper = productOutboxMapper;
        this.rabbitTemplate = rabbitTemplate;
        this.redissonClient = redissonClient;
        this.rabbitTemplate.setMandatory(true);
        this.rabbitTemplate.setReturnsCallback(returned -> log.warn(
                "商品事件路由返回，routingKey={}, replyCode={}",
                returned.getRoutingKey(),
                returned.getReplyCode()
        ));
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 3000)
    @Transactional(rollbackFor = Exception.class)
    public void publishPending() {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException exception) {
            log.warn("Product outbox lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return;
        }
        if (!locked) {
            return;
        }
        try {
            LocalDateTime now = LocalDateTime.now();
            List<ProductOutboxEntity> pendingEvents = productOutboxMapper.selectList(
                    Wrappers.lambdaQuery(ProductOutboxEntity.class)
                            .in(ProductOutboxEntity::getStatus, List.of("PENDING", "RETRY"))
                            .le(ProductOutboxEntity::getNextRetryAt, now)
                            .orderByAsc(ProductOutboxEntity::getCreatedAt)
                            .last("LIMIT " + batchSize)
            );

            for (ProductOutboxEntity event : pendingEvents) {
                try {
                    publish(event);
                    event.setStatus("PUBLISHED");
                    event.setPublishedAt(LocalDateTime.now());
                    productOutboxMapper.updateById(event);
                } catch (Exception exception) {
                    if (exception instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    }
                    int retryCount = event.getRetryCount() + 1;
                    event.setRetryCount(retryCount);
                    event.setStatus("RETRY");
                    event.setNextRetryAt(LocalDateTime.now().plusSeconds(Math.min(300, retryCount * 5L)));
                    productOutboxMapper.updateById(event);
                    log.error("Failed to publish product event {}", event.getEventId(), exception);
                }
            }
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
            log.warn("Product outbox unlock failed: {}", exception.getClass().getSimpleName());
        }
    }

    private void publish(ProductOutboxEntity event) throws Exception {
        CorrelationData correlationData = new CorrelationData(event.getEventId());
        rabbitTemplate.convertAndSend(
                ProductRabbitConfig.EXCHANGE,
                ProductRabbitConfig.ROUTING_KEY,
                event.getPayload(),
                correlationData
        );
        CorrelationData.Confirm confirm = correlationData.getFuture().get(5, TimeUnit.SECONDS);
        if (correlationData.getReturned() != null) {
            throw new IllegalStateException("商品事件无法路由到搜索队列");
        }
        if (!confirm.isAck()) {
            throw new IllegalStateException("Broker未确认商品事件：" + confirm.getReason());
        }
    }
}
