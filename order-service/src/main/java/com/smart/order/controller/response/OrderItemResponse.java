package com.smart.order.controller.response;

import com.smart.order.infrastructure.po.OrderItemEntity;
import com.smart.product.api.dto.SkuSpecDTO;

import java.math.BigDecimal;
import java.util.List;

public record OrderItemResponse(
        Long id,
        Long skuId,
        Long spuId,
        String skuNo,
        String skuName,
        List<SkuSpecDTO> specs,
        String imageUrl,
        BigDecimal unitPrice,
        Integer quantity,
        BigDecimal lineTotal
) {
    public static OrderItemResponse fromEntity(OrderItemEntity entity, List<SkuSpecDTO> specs) {
        return new OrderItemResponse(
                entity.getId(),
                entity.getSkuId(),
                entity.getSpuId(),
                entity.getSkuNo(),
                entity.getSkuName(),
                specs,
                entity.getImageUrl(),
                entity.getUnitPrice(),
                entity.getQuantity(),
                entity.getLineTotal()
        );
    }
}
