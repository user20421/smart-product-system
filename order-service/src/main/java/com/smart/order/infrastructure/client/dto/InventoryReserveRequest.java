package com.smart.order.infrastructure.client.dto;

public record InventoryReserveRequest(Long memberId, String orderNo, Long skuId, Integer quantity) {
}
