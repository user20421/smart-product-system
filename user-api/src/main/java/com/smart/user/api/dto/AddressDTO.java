package com.smart.user.api.dto;

public record AddressDTO(
        String receiverName,
        String receiverPhone,
        String province,
        String city,
        String district,
        String detail
) {
}
