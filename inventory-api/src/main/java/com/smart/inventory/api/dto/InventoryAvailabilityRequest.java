package com.smart.inventory.api.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.Set;

public record InventoryAvailabilityRequest(
        @NotEmpty(message = "SKU ID列表不能为空")
        @Size(max = 200, message = "单次最多查询200个SKU")
        Set<@Positive(message = "SKU ID必须大于0") Long> skuIds
) {
}
