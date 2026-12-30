package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.domain.enums.OrderStatus;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(prefix = "order.expiration", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OrderExpirationService {

    private static final Logger log = LoggerFactory.getLogger(OrderExpirationService.class);
    private static final String LOCK_KEY = "order:expiration:lock";

    private final OrderMapper orderMapper;
    private final OrderCancellationService orderCancellationService;
    private final RedissonClient redissonClient;
    private final int batchSize;

    public OrderExpirationService(
            OrderMapper orderMapper,
            OrderCancellationService orderCancellationService,
            RedissonClient redissonClient,
            @Value("${order.expiration.batch-size:100}") int batchSize
    ) {
        this.orderMapper = orderMapper;
        this.orderCancellationService = orderCancellationService;
        this.redissonClient = redissonClient;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${order.expiration.scan-delay-ms:60000}")
    public void cancelExpiredOrders() {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException exception) {
            log.warn("Order expiration lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return;
        }
        if (!locked) {
            return;
        }
        try {
            LocalDateTime now = LocalDateTime.now();
            List<OrderEntity> expiredOrders = orderMapper.selectList(
                    Wrappers.lambdaQuery(OrderEntity.class)
                            .and(wrapper -> wrapper
                                    .eq(OrderEntity::getStatus, OrderStatus.PENDING_PAYMENT)
                                    .le(OrderEntity::getExpiresAt, now)
                                    .or()
                                    .eq(OrderEntity::getStatus, OrderStatus.CANCELLING)
                                    .le(OrderEntity::getUpdatedAt, now.minusMinutes(1)))
                            .orderByAsc(OrderEntity::getExpiresAt)
                            .last("LIMIT " + batchSize)
            );
            for (OrderEntity order : expiredOrders) {
                try {
                    orderCancellationService.cancelExpired(order.getId());
                } catch (RuntimeException exception) {
                    log.warn("超时订单 {} 自动取消失败，将在下次扫描时重试", order.getOrderNo(), exception);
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
            log.warn("Order expiration unlock failed: {}", exception.getClass().getSimpleName());
        }
    }
}
