package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(prefix = "order.after-sale-recovery", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AfterSaleRecoveryService {

    private static final Logger log = LoggerFactory.getLogger(AfterSaleRecoveryService.class);
    private static final String LOCK_KEY = "order:after-sale-recovery:lock";

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleService afterSaleService;
    private final RedissonClient redissonClient;
    private final Duration staleAfter;
    private final int batchSize;

    public AfterSaleRecoveryService(
            AfterSaleMapper afterSaleMapper,
            AfterSaleService afterSaleService,
            RedissonClient redissonClient,
            @Value("${order.after-sale-recovery.stale-after:PT1M}") Duration staleAfter,
            @Value("${order.after-sale-recovery.batch-size:100}") int batchSize
    ) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleService = afterSaleService;
        this.redissonClient = redissonClient;
        this.staleAfter = staleAfter;
        this.batchSize = batchSize;
    }

    @Scheduled(
            fixedDelayString = "${order.after-sale-recovery.scan-delay-ms:60000}",
            initialDelayString = "${order.after-sale-recovery.initial-delay-ms:60000}"
    )
    public void recoverApprovedAfterSales() {
        RLock lock;
        boolean locked;
        try {
            lock = redissonClient.getLock(LOCK_KEY);
            locked = lock.tryLock(0, TimeUnit.SECONDS);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            return;
        } catch (RuntimeException exception) {
            log.warn("After-sale recovery lock is unavailable; skip this run: {}", exception.getClass().getSimpleName());
            return;
        }
        if (!locked) {
            return;
        }
        try {
            List<AfterSaleEntity> pendingRecovery = afterSaleMapper.selectList(
                    Wrappers.lambdaQuery(AfterSaleEntity.class)
                            .eq(AfterSaleEntity::getStatus, AfterSaleStatus.APPROVED)
                            .le(AfterSaleEntity::getUpdatedAt, LocalDateTime.now().minus(staleAfter))
                            .orderByAsc(AfterSaleEntity::getUpdatedAt)
                            .last("LIMIT " + batchSize)
            );
            for (AfterSaleEntity afterSale : pendingRecovery) {
                try {
                    afterSaleService.approve(afterSale.getId());
                } catch (RuntimeException exception) {
                    log.warn("售后单 {} 的库存回补暂未成功，将在下次扫描时重试", afterSale.getAfterSaleNo(), exception);
                }
            }
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (RuntimeException exception) {
                log.warn("After-sale recovery unlock failed: {}", exception.getClass().getSimpleName());
            }
        }
    }
}
