package com.smart.promotion.controller.response;

import java.math.BigDecimal;
import java.util.List;

public record PromotionProductResponse(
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
        List<PromotionSkuResponse> skus
) {
}
