package com.smart.product.controller.admin.response;

import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.infrastructure.po.BrandEntity;

import java.time.LocalDateTime;

public record BrandResponse(
        Long id,
        String name,
        String englishName,
        String logoUrl,
        String firstLetter,
        String description,
        Integer sort,
        BrandStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer version
) {

    public static BrandResponse fromEntity(BrandEntity entity) {
        return new BrandResponse(
                entity.getId(),
                entity.getName(),
                entity.getEnglishName(),
                entity.getLogoUrl(),
                entity.getFirstLetter(),
                entity.getDescription(),
                entity.getSort(),
                entity.getStatus(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion()
        );
    }
}
