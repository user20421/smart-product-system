package com.smart.search.infrastructure.messaging;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record ProductEventMessage(
        String eventId,
        String eventType,
        String aggregateId,
        Instant occurredAt,
        ProductPayload product
) {
    public record ProductPayload(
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
            String status,
            Instant publishedAt,
            Instant updatedAt,
            List<SkuPayload> skus
    ) {
    }

    public record SkuPayload(
            Long id,
            String skuNo,
            String skuName,
            BigDecimal price,
            BigDecimal marketPrice,
            String barcode,
            String imageUrl,
            String status,
            List<SpecPayload> specs
    ) {
    }

    public record SpecPayload(String name, String value, Integer sort) {
    }
}
