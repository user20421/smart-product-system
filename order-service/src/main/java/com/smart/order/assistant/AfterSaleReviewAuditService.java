package com.smart.order.assistant;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.order.infrastructure.mapper.AfterSaleReviewAuditMapper;
import com.smart.order.infrastructure.mapper.AfterSaleReviewStatusCount;
import com.smart.order.infrastructure.po.AfterSaleReviewAuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class AfterSaleReviewAuditService {

    private final AfterSaleReviewAuditMapper auditMapper;
    private final ObjectMapper objectMapper;

    public AfterSaleReviewAuditService(AfterSaleReviewAuditMapper auditMapper, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void record(Long adminId, AfterSaleReviewAuditRequest request) {
        if (adminId == null || adminId <= 0) {
            throw new IllegalArgumentException("管理员身份无效");
        }
        AfterSaleReviewAuditEntity entity = new AfterSaleReviewAuditEntity();
        entity.setReviewId(request.reviewId());
        entity.setAdminId(adminId);
        entity.setAfterSaleId(request.afterSaleId());
        entity.setAfterSaleVersion(request.afterSaleVersion());
        entity.setMode(request.mode());
        entity.setStatus(request.status());
        entity.setDecision(request.decision());
        entity.setSummary(request.summary());
        entity.setAnalysisJson(write(request.analysis()));
        entity.setCriticJson(write(request.critic()));
        entity.setRulesJson(write(request.rules()));
        entity.setResultJson(write(request.result()));
        entity.setMessage(request.message());
        auditMapper.insert(entity);
    }

    @Transactional(readOnly = true)
    public List<AfterSaleReviewAuditResponse> list(String reviewId, Long adminId) {
        return auditMapper.selectList(Wrappers.lambdaQuery(AfterSaleReviewAuditEntity.class)
                        .eq(AfterSaleReviewAuditEntity::getReviewId, reviewId)
                        .eq(AfterSaleReviewAuditEntity::getAdminId, adminId)
                        .orderByAsc(AfterSaleReviewAuditEntity::getId)
                        .last("LIMIT 100"))
                .stream()
                .map(entity -> new AfterSaleReviewAuditResponse(
                        entity.getId(), entity.getReviewId(), entity.getAfterSaleId(), entity.getStatus(),
                        entity.getDecision(), entity.getSummary(), entity.getMessage(), entity.getCreatedAt()
                ))
                .toList();
    }

    public List<Long> pendingAutomatic(int limit, AssistantMode mode) {
        return auditMapper.findPendingAutomatic(limit, mode.getCode());
    }

    public List<AfterSaleReviewStatusCount> automaticDailyStatusCounts() {
        return auditMapper.findAutomaticDailyStatusCounts();
    }

    private String write(Map<String, Object> value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("审核记录无法序列化", exception);
        }
    }
}
