package com.smart.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.smart.common.exception.BusinessException;
import com.smart.order.domain.enums.AfterSaleStatus;
import com.smart.order.infrastructure.mapper.AfterSaleItemMapper;
import com.smart.order.infrastructure.mapper.AfterSaleMapper;
import com.smart.order.infrastructure.mapper.RefundRecordMapper;
import com.smart.order.infrastructure.po.AfterSaleEntity;
import com.smart.order.infrastructure.po.AfterSaleItemEntity;
import com.smart.order.infrastructure.po.RefundRecordEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class AfterSalePersistenceService {

    private final AfterSaleMapper afterSaleMapper;
    private final AfterSaleItemMapper afterSaleItemMapper;
    private final RefundRecordMapper refundRecordMapper;

    public AfterSalePersistenceService(
            AfterSaleMapper afterSaleMapper,
            AfterSaleItemMapper afterSaleItemMapper,
            RefundRecordMapper refundRecordMapper
    ) {
        this.afterSaleMapper = afterSaleMapper;
        this.afterSaleItemMapper = afterSaleItemMapper;
        this.refundRecordMapper = refundRecordMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void create(AfterSaleEntity afterSale, List<AfterSaleItemEntity> items) {
        afterSaleMapper.insert(afterSale);
        for (AfterSaleItemEntity item : items) {
            afterSaleItemMapper.insert(item);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean markApproved(AfterSaleEntity afterSale) {
        afterSale.setStatus(AfterSaleStatus.APPROVED);
        afterSale.setReviewedAt(LocalDateTime.now());
        return afterSaleMapper.updateById(afterSale) > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean markRejected(AfterSaleEntity afterSale) {
        afterSale.setStatus(AfterSaleStatus.REJECTED);
        afterSale.setReviewedAt(LocalDateTime.now());
        return afterSaleMapper.updateById(afterSale) > 0;
    }

    @Transactional(rollbackFor = Exception.class)
    public void complete(AfterSaleEntity afterSale) {
        RefundRecordEntity refund = new RefundRecordEntity();
        refund.setId(IdWorker.getId());
        refund.setRefundNo("RF" + refund.getId());
        refund.setAfterSaleId(afterSale.getId());
        refund.setAmount(afterSale.getRefundAmount());
        refund.setChannel("SIMULATED");
        refund.setStatus("SUCCESS");
        refund.setCreatedAt(LocalDateTime.now());
        refundRecordMapper.insert(refund);

        afterSale.setStatus(AfterSaleStatus.COMPLETED);
        afterSale.setCompletedAt(LocalDateTime.now());
        if (afterSaleMapper.updateById(afterSale) == 0) {
            throw new BusinessException("AFTER_SALE_VERSION_CONFLICT", "售后申请已被处理，请刷新后重试", HttpStatus.CONFLICT);
        }
    }
}
