package com.smart.product.controller.admin.response;

import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.infrastructure.po.ProductSpuEntity;

import java.time.LocalDateTime;

public record ProductResponse(
        Long id,
        String spuNo,
        Long categoryId,
        String categoryName,
        Long brandId,
        String brandName,
        String name,
        String subTitle,
        String mainImage,
        String detailHtml,
        ProductStatus status,
        LocalDateTime publishedAt,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer version
) {

    public static ProductResponse fromEntity(
            ProductSpuEntity entity,
            String categoryName,
            String brandName
    ) {
        return new ProductResponse(
                entity.getId(),
                entity.getSpuNo(),
                entity.getCategoryId(),
                categoryName,
                entity.getBrandId(),
                brandName,
                entity.getName(),
                entity.getSubTitle(),
                entity.getMainImage(),
                entity.getDetailHtml(),
                entity.getStatus(),
                entity.getPublishedAt(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getVersion()
        );
    }
}
