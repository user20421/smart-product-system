package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.inventory.api.InventoryClient;
import com.smart.order.infrastructure.mapper.OrderInventoryRecoveryMapper;
import com.smart.order.infrastructure.mapper.OrderMapper;
import com.smart.order.infrastructure.po.OrderEntity;
import com.smart.order.infrastructure.po.OrderInventoryRecoveryEntity;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class OrderInventoryRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(OrderInventoryRecoveryService.class);
    private static final String LOCK_KEY = "order:inventory-recovery:lock";

    private final OrderInventoryRecoveryMapper recoveryMapper;
    private final OrderMapper orderMapper;
    private final InventoryClient inventoryClient;
    private final RemoteCallExecutor remoteCallExecutor;
    private final RedissonClient redissonClient;
    private final int batchSize;

    @Value("${order.inventory-recovery.completed-retention-days:30}")
    private int completedRetentionDays = 30;

    @Value("${order.inventory-recovery.cleanup-batch-size:1000}")
    private int cleanupBatchSize = 1000;

    public OrderInventoryRecoveryService(
            OrderInventoryRecoveryMapper recoveryMapper,
            OrderMapper orderMapper,
            InventoryClient inventoryClient,
            RemoteCallExecutor remoteCallExecutor,
            RedissonClient redissonClient,
            @Value("${order.inventory-recovery.batch-size:100}") int batchSize
    ) {
        this.recoveryMapper = recoveryMapper;
        this.orderMapper = orderMapper;
        this.inventoryClient = inventoryClient;
        this.remoteCallExecutor = remoteCallExecutor;
        this.redissonClient = redissonClient;
        this.batchSize = batchSize;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void prepare(String orderNo) {
        LocalDateTime now = LocalDateTime.now();
        OrderInventoryRecoveryEntity recovery = new OrderInventoryRecoveryEntity();
        recovery.setId(IdWorker.getId());
        recovery.setOrderNo(orderNo);
        recovery.setStatus("IN_PROGRESS");
        recovery.setRetryCount(0);
        recovery.setNextRetryAt(now.plusMinutes(2));
        recovery.setCreatedAt(now);
        recovery.setUpdatedAt(now);
        recovery.setVersion(0);
        recoveryMapper.insert(recovery);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, rollbackFor = Exception.class)
    public void requireRelease(String orderNo) {
        OrderInventoryRecoveryEntity recovery = getByOrderNo(orderNo);
        if (recovery == null || "COMPLETED".equals(recovery.getStatus())) {
            return;
        }
        recovery.setStatus("PENDING");
        recovery.setNextRetryAt(LocalDateTime.now());
        recovery.setUpdatedAt(LocalDateTime.now());
        recoveryMapper.updateById(recovery);
        recoverOrder(orderNo);
    }

    public void complete(String orderNo) {
        try {
            OrderInventoryRecoveryEntity recovery = getByOrderNo(orderNo);
            if (recovery != null) {
                markCompleted(recovery);
            }
        } catch (RuntimeException exception) {
            log.warn("订单 {} 的库存恢复记录暂未关闭，将由定时任务核对", orderNo, exception);
        }
    }

    @Scheduled(
            fixedDelayString = "${order.inventory-recovery.scan-delay-ms:60000}",
            initialDelayString = "${order.inventory-recovery.initial-delay-ms:60000}"
    )
    public void recoverPending() {
        runWithLock(() -> {
            List<OrderInventoryRecoveryEntity> recoveries = recoveryMapper.selectList(
                    Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                            .in(OrderInventoryRecoveryEntity::getStatus, List.of("IN_PROGRESS", "PENDING", "RETRY"))
                            .le(OrderInventoryRecoveryEntity::getNextRetryAt, LocalDateTime.now())
                            .orderByAsc(OrderInventoryRecoveryEntity::getCreatedAt)
                            .last("LIMIT " + batchSize)
            );
            for (OrderInventoryRecoveryEntity recovery : recoveries) {
                try {
                    recoverOne(recovery);
                } catch (RuntimeException exception) {
                    log.warn("订单 {} 的库存恢复失败，将在下次扫描时重试", recovery.getOrderNo(), exception);
                }
            }
        });
    }

    @Scheduled(
            fixedDelayString = "${order.inventory-recovery.cleanup-delay-ms:3600000}",
            initialDelayString = "${order.inventory-recovery.cleanup-initial-delay-ms:300000}"
    )
    public void cleanupCompleted() {
        runWithLock(() -> {
            int deleted = recoveryMapper.delete(
                    Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                            .eq(OrderInventoryRecoveryEntity::getStatus, "COMPLETED")
                            .lt(OrderInventoryRecoveryEntity::getUpdatedAt,
                                    LocalDateTime.now().minusDays(completedRetentionDays))
                            .last("LIMIT " + cleanupBatchSize)
            );
            if (deleted > 0) {
                log.info("Removed {} completed order inventory recovery records older than {} days",
                        deleted, completedRetentionDays);
            }
        });
    }

    public void recoverOrder(String orderNo) {
        runWithLock(() -> {
            OrderInventoryRecoveryEntity recovery = getByOrderNo(orderNo);
            if (recovery != null && !"COMPLETED".equals(recovery.getStatus())) {
                recoverOne(recovery);
            }
        });
    }

    private void recoverOne(OrderInventoryRecoveryEntity recovery) {
        OrderEntity order = orderMapper.selectOne(
                Wrappers.lambdaQuery(OrderEntity.class).eq(OrderEntity::getOrderNo, recovery.getOrderNo())
        );
        if (order == null) {
            try {
                remoteCallExecutor.run(() -> inventoryClient.release(recovery.getOrderNo()), "库存服务");
            } catch (RuntimeException exception) {
                markRetry(recovery, exception);
                return;
            }
        }
        markCompleted(recovery);
    }

    private void markRetry(OrderInventoryRecoveryEntity recovery, RuntimeException exception) {
        int retryCount = recovery.getRetryCount() + 1;
        recovery.setRetryCount(retryCount);
        recovery.setStatus("RETRY");
        recovery.setNextRetryAt(LocalDateTime.now().plusSeconds(Math.min(300, retryCount * 5L)));
        recovery.setLastError(errorText(exception));
        recovery.setUpdatedAt(LocalDateTime.now());
        recoveryMapper.updateById(recovery);
        log.warn("订单 {} 的库存释放暂未成功，已保留恢复记录", recovery.getOrderNo(), exception);
    }

    private void markCompleted(OrderInventoryRecoveryEntity recovery) {
        if ("COMPLETED".equals(recovery.getStatus())) {
            return;
        }
        recovery.setStatus("COMPLETED");
        recovery.setNextRetryAt(LocalDateTime.now());
        recovery.setLastError(null);
        recovery.setUpdatedAt(LocalDateTime.now());
        recoveryMapper.updateById(recovery);
    }

    private OrderInventoryRecoveryEntity getByOrderNo(String orderNo) {
        return recoveryMapper.selectOne(
                Wrappers.lambdaQuery(OrderInventoryRecoveryEntity.class)
                        .eq(OrderInventoryRecoveryEntity::getOrderNo, orderNo)
        );
    }

    private String errorText(RuntimeException exception) {
        String value = exception.toString();
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }

    private void runWithLock(Runnable action) {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException exception) {
            log.warn("Order inventory recovery lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return;
        }
        if (!locked) {
            return;
        }
        try {
            action.run();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("Order inventory recovery unlock failed: {}", exception.getClass().getSimpleName());
            }
        }
    }
}
