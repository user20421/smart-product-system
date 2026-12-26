package com.smart.order.infrastructure.client.dto;

public record AddressDTO(
        String receiverName,
        String receiverPhone,
        String province,
        String city,
        String district,
        String detail
) {
}
