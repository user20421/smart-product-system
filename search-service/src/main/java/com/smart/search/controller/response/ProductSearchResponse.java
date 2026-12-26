package com.smart.search.controller.response;

import com.smart.search.infrastructure.elasticsearch.ProductSearchDocument;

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
}
