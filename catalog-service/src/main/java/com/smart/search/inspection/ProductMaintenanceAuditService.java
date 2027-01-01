package com.smart.search.inspection;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.product.infrastructure.mapper.ProductMaintenanceAuditMapper;
import com.smart.product.infrastructure.po.ProductMaintenanceAuditEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class ProductMaintenanceAuditService {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final ProductMaintenanceAuditMapper auditMapper;
    private final ObjectMapper objectMapper;

    public ProductMaintenanceAuditService(ProductMaintenanceAuditMapper auditMapper, ObjectMapper objectMapper) {
        this.auditMapper = auditMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void record(Long adminId, MaintenanceAuditRequest request) {
        if (adminId == null || adminId <= 0) {
            throw new IllegalArgumentException("管理员身份无效");
        }
        ProductMaintenanceAuditEntity entity = new ProductMaintenanceAuditEntity();
        entity.setActionId(request.actionId());
        entity.setAdminId(adminId);
        entity.setActionType(request.type());
        entity.setStatus(request.status());
        entity.setMessage(request.message());
        entity.setPreviewJson(write(request.preview()));
        entity.setResultJson(write(request.result()));
        entity.setActionCreatedAt(request.createdAt());
        entity.setExpiresAt(request.expiresAt());
        entity.setStartedAt(request.startedAt());
        entity.setAttempted(Boolean.TRUE.equals(request.attempted()));
        auditMapper.insert(entity);
    }

    @Transactional(readOnly = true)
    public List<MaintenanceAuditResponse> list(String actionId, Long adminId) {
        return auditMapper.selectList(Wrappers.lambdaQuery(ProductMaintenanceAuditEntity.class)
                        .eq(ProductMaintenanceAuditEntity::getActionId, actionId)
                        .eq(ProductMaintenanceAuditEntity::getAdminId, adminId)
                        .orderByAsc(ProductMaintenanceAuditEntity::getId)
                        .last("LIMIT 100"))
                .stream()
                .map(this::toResponse)
                .toList();
    }

    private MaintenanceAuditResponse toResponse(ProductMaintenanceAuditEntity entity) {
        return new MaintenanceAuditResponse(
                entity.getId(),
                entity.getActionId(),
                entity.getAdminId(),
                entity.getActionType(),
                entity.getStatus(),
                entity.getMessage(),
                read(entity.getPreviewJson()),
                read(entity.getResultJson()),
                entity.getActionCreatedAt(),
                entity.getExpiresAt(),
                entity.getStartedAt(),
                Boolean.TRUE.equals(entity.getAttempted()),
                entity.getCreatedAt()
        );
    }

    private String write(Map<String, Object> value) {
        if (value == null || value.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("操作审计内容无法序列化", exception);
        }
    }

    private Map<String, Object> read(String value) {
        if (value == null || value.isBlank()) {
            return Map.of();
        }
        try {
            return objectMapper.readValue(value, MAP_TYPE);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("操作审计内容无法读取", exception);
        }
    }
}
