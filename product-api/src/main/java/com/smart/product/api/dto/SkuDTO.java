package com.smart.product.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record SkuDTO(
        Long id,
        Long spuId,
        String spuName,
        String spuStatus,
        String skuNo,
        String skuName,
        BigDecimal price,
        String imageUrl,
        String status,
        List<SkuSpecDTO> specs
) {
}
