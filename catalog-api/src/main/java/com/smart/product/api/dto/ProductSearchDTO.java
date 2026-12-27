package com.smart.product.api.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductSearchDTO(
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
        List<ProductSearchSkuDTO> skus
) {
}
