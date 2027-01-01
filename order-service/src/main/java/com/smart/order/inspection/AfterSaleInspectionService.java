package com.smart.order.inspection;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class AfterSaleInspectionService {

    private final AfterSaleMapper afterSaleMapper;

    public AfterSaleInspectionService(AfterSaleMapper afterSaleMapper) {
        this.afterSaleMapper = afterSaleMapper;
    }

    @Transactional(readOnly = true)
    public AfterSaleBacklogResponse backlog(int staleHours, int limit) {
        if (staleHours < 1 || staleHours > 168) {
            throw new IllegalArgumentException("售后积压阈值必须在1到168小时之间");
        }
        if (limit < 1 || limit > 5) {
            throw new IllegalArgumentException("售后积压结果最多返回5条");
        }
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime staleBefore = now.minusHours(staleHours);
        long pendingCount = afterSaleMapper.selectCount(
                Wrappers.lambdaQuery(AfterSaleEntity.class).eq(AfterSaleEntity::getStatus, AfterSaleStatus.PENDING)
        );
        long staleCount = afterSaleMapper.selectCount(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getStatus, AfterSaleStatus.PENDING)
                        .le(AfterSaleEntity::getCreatedAt, staleBefore)
        );
        List<AfterSaleBacklogItem> records = afterSaleMapper.selectList(
                Wrappers.lambdaQuery(AfterSaleEntity.class)
                        .eq(AfterSaleEntity::getStatus, AfterSaleStatus.PENDING)
                        .orderByAsc(AfterSaleEntity::getCreatedAt)
                        .last("LIMIT " + limit)
        ).stream().map(entity -> toItem(entity, now)).toList();
        long oldestPendingHours = records.isEmpty() ? 0 : records.getFirst().waitingHours();
        return new AfterSaleBacklogResponse(staleHours, pendingCount, staleCount, oldestPendingHours, records);
    }

    private AfterSaleBacklogItem toItem(AfterSaleEntity entity, LocalDateTime now) {
        long waitingHours = Math.max(0, Duration.between(entity.getCreatedAt(), now).toHours());
        return new AfterSaleBacklogItem(
                entity.getId(), entity.getAfterSaleNo(), entity.getOrderNo(), waitingHours, entity.getCreatedAt()
        );
    }
}
