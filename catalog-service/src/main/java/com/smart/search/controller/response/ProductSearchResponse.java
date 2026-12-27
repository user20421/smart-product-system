package com.smart.search.controller.response;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;
import com.smart.search.infrastructure.messaging.ProductEventMessage;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductSearchResponse(
        Long id,
        String spuNo,
        String name,
        String subTitle,
        String mainImage,
        Long categoryId,
        String categoryName,
        List<Long> categoryPath,
        Long brandId,
        String brandName,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        Instant updatedAt,
        List<ProductSearchSkuResponse> skus
) {
    public static ProductSearchResponse fromDocument(ProductSearchDocument document) {
        return new ProductSearchResponse(
                document.getId(),
                document.getSpuNo(),
                document.getName(),
                document.getSubTitle(),
                document.getMainImage(),
                document.getCategoryId(),
                document.getCategoryName(),
                document.getCategoryPath(),
                document.getBrandId(),
                document.getBrandName(),
                document.getMinPrice(),
                document.getMaxPrice(),
                document.getUpdatedAt(),
                document.getSkus().stream().map(ProductSearchSkuResponse::fromDocument).toList()
        );
    }

    public static ProductSearchResponse fromPayload(ProductEventMessage.ProductPayload payload) {
        List<ProductEventMessage.SkuPayload> enabledSkus = payload.skus().stream()
                .filter(sku -> "ENABLED".equals(sku.status()))
                .toList();
        BigDecimal minPrice = enabledSkus.stream()
                .map(ProductEventMessage.SkuPayload::price)
                .min(BigDecimal::compareTo)
                .orElse(null);
        BigDecimal maxPrice = enabledSkus.stream()
                .map(ProductEventMessage.SkuPayload::price)
                .max(BigDecimal::compareTo)
                .orElse(null);
        return new ProductSearchResponse(
                payload.id(),
                payload.spuNo(),
                payload.name(),
                payload.subTitle(),
                payload.mainImage(),
                payload.categoryId(),
                payload.categoryName(),
                payload.categoryPath(),
                payload.brandId(),
                payload.brandName(),
                minPrice,
                maxPrice,
                payload.updatedAt(),
                enabledSkus.stream().map(ProductSearchSkuResponse::fromPayload).toList()
        );
    }
}
