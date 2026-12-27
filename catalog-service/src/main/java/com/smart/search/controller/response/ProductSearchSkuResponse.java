package com.smart.search.controller.response;

import com.smart.search.infrastructure.elasticsearch.ProductSkuDocument;
import com.smart.search.infrastructure.messaging.ProductEventMessage;

import java.math.BigDecimal;
import java.util.List;

public record ProductSearchSkuResponse(
        Long id,
        String skuNo,
        String skuName,
        BigDecimal price,
        BigDecimal marketPrice,
        String barcode,
        String imageUrl,
        String status,
        List<ProductSpecResponse> specs
) {
    public static ProductSearchSkuResponse fromDocument(ProductSkuDocument document) {
        return new ProductSearchSkuResponse(
                document.getId(),
                document.getSkuNo(),
                document.getSkuName(),
                document.getPrice(),
                document.getMarketPrice(),
                document.getBarcode(),
                document.getImageUrl(),
                document.getStatus(),
                document.getSpecs().stream()
                        .map(spec -> new ProductSpecResponse(spec.getName(), spec.getValue()))
                        .toList()
        );
    }

    public static ProductSearchSkuResponse fromPayload(ProductEventMessage.SkuPayload payload) {
        return new ProductSearchSkuResponse(
                payload.id(),
                payload.skuNo(),
                payload.skuName(),
                payload.price(),
                payload.marketPrice(),
                payload.barcode(),
                payload.imageUrl(),
                payload.status(),
                payload.specs().stream()
                        .map(spec -> new ProductSpecResponse(spec.name(), spec.value()))
                        .toList()
        );
    }

    public record ProductSpecResponse(String name, String value) {
    }
}
