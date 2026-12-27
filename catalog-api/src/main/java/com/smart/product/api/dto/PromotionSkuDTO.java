package com.smart.product.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record PromotionSkuDTO(
        Long id,
        String skuNo,
        String skuName,
        BigDecimal originalPrice,
        BigDecimal promotionPrice,
        String imageUrl,
        List<SkuSpecDTO> specs
) {
}
