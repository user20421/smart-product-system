package com.smart.promotion.controller.response;

import com.smart.product.api.dto.SkuSpecDTO;

import java.math.BigDecimal;
import java.util.List;

public record PromotionSkuResponse(
        Long id,
        String skuNo,
        String skuName,
        BigDecimal originalPrice,
        BigDecimal promotionPrice,
        String imageUrl,
        List<SkuSpecDTO> specs
) {
}
