package com.smart.product.controller.admin.response;

import com.smart.product.domain.enums.SkuStatus;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record SkuResponse(
        Long id,
        Long spuId,
        String skuNo,
        String skuName,
        List<SkuSpecResponse> specs,
        BigDecimal price,
        BigDecimal marketPrice,
        String barcode,
        String imageUrl,
        SkuStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Integer version
) {
}
