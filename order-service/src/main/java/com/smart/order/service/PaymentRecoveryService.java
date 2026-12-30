package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.controller.request.PayOrderRequest;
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

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(prefix = "order.payment-recovery", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PaymentRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(PaymentRecoveryService.class);
    private static final String LOCK_KEY = "order:payment-recovery:lock";

    private final OrderMapper orderMapper;
    private final PaymentService paymentService;
    private final RedissonClient redissonClient;
    private final Duration staleAfter;
    private final int batchSize;

    public PaymentRecoveryService(
            OrderMapper orderMapper,
            PaymentService paymentService,
            RedissonClient redissonClient,
            @Value("${order.payment-recovery.stale-after:PT1M}") Duration staleAfter,
            @Value("${order.payment-recovery.batch-size:100}") int batchSize
    ) {
        this.orderMapper = orderMapper;
        this.paymentService = paymentService;
        this.redissonClient = redissonClient;
        this.staleAfter = staleAfter;
        this.batchSize = batchSize;
    }

    @Scheduled(fixedDelayString = "${order.payment-recovery.scan-delay-ms:60000}")
    public void recoverStalePayments() {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException exception) {
            log.warn("Payment recovery lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return;
        }
        if (!locked) {
            return;
        }
        try {
            List<OrderEntity> payingOrders = orderMapper.selectList(
                    Wrappers.lambdaQuery(OrderEntity.class)
                            .eq(OrderEntity::getStatus, OrderStatus.PAYING)
                            .le(OrderEntity::getUpdatedAt, LocalDateTime.now().minus(staleAfter))
                            .orderByAsc(OrderEntity::getUpdatedAt)
                            .last("LIMIT " + batchSize)
            );
            for (OrderEntity order : payingOrders) {
                try {
                    paymentService.pay(
                            order.getMemberId(),
                            order.getId(),
                            new PayOrderRequest("RECOVERY:" + order.getOrderNo())
                    );
                } catch (RuntimeException exception) {
                    log.warn("订单 {} 支付中状态恢复失败，将在下次扫描时重试", order.getOrderNo(), exception);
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
            log.warn("Payment recovery unlock failed: {}", exception.getClass().getSimpleName());
        }
    }
}
