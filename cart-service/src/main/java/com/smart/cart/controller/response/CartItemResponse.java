package com.smart.cart.controller.response;

import com.smart.cart.infrastructure.po.CartItemEntity;

import java.math.BigDecimal;

public record CartItemResponse(
        Long id,
        Long skuId,
        String skuName,
        BigDecimal skuPrice,
        String imageUrl,
        Integer quantity,
        Boolean selected,
        BigDecimal lineTotal,
        Integer version
) {
    public static CartItemResponse fromEntity(CartItemEntity entity) {
        return new CartItemResponse(
                entity.getId(),
                entity.getSkuId(),
                entity.getSkuName(),
                entity.getSkuPrice(),
                entity.getImageUrl(),
                entity.getQuantity(),
                entity.getSelected(),
                entity.getSkuPrice().multiply(BigDecimal.valueOf(entity.getQuantity())),
                entity.getVersion()
        );
    }
}
