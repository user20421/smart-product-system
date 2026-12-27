package com.smart.inventory.api.dto;

public record InventoryAvailabilityResponse(
        Long skuId,
        Long availableQty,
        Long lockedQty
) {
}
