package com.smart.product.api.dto;

import java.math.BigDecimal;
import java.util.List;

public record ProductSearchSkuDTO(
        Long id,
        String skuNo,
        String skuName,
        BigDecimal price,
        BigDecimal marketPrice,
        String barcode,
        String imageUrl,
        String status,
        List<SkuSpecDTO> specs
) {
}
