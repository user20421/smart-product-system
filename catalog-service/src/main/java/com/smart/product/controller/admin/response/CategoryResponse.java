package com.smart.product.controller.admin.response;

import com.smart.product.domain.enums.CategoryStatus;
import com.smart.product.infrastructure.po.CategoryEntity;

import java.time.LocalDateTime;
import java.util.List;

public record CategoryResponse(
        Long id,
        Long parentId,
        String name,
        Integer level,
        String path,
        Integer sort,
        CategoryStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer version,
        List<CategoryResponse> children
) {

    public static CategoryResponse fromEntity(CategoryEntity entity) {
        return fromEntity(entity, List.of());
    }

    public static CategoryResponse fromEntity(CategoryEntity entity, List<CategoryResponse> children) {
        return new CategoryResponse(
                entity.getId(),
                entity.getParentId(),
                entity.getName(),
                entity.getLevel(),
                entity.getPath(),
                entity.getSort(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion(),
                children
        );
    }
}
