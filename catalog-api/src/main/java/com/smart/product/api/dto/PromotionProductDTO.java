package com.smart.product.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record PromotionProductDTO(
        Long id,
        String spuNo,
        String name,
        String subTitle,
        String mainImage,
        String categoryName,
        String brandName,
        BigDecimal minOriginalPrice,
        BigDecimal maxOriginalPrice,
        BigDecimal minPromotionPrice,
        BigDecimal maxPromotionPrice,
        List<PromotionSkuDTO> skus
) {
}
