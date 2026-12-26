package com.smart.member.controller.response;

import com.smart.member.infrastructure.po.MemberAddressEntity;

public record AddressResponse(
        Long id,
        Long memberId,
        String receiverName,
        String receiverPhone,
        String province,
        String city,
        String district,
        String detail,
        Boolean isDefault,
        Integer version
) {
    public static AddressResponse fromEntity(MemberAddressEntity entity) {
        return new AddressResponse(
                entity.getId(),
                entity.getMemberId(),
                entity.getReceiverName(),
                entity.getReceiverPhone(),
                entity.getProvince(),
                entity.getCity(),
                entity.getDistrict(),
                entity.getDetail(),
                entity.getIsDefault(),
                entity.getVersion()
        );
    }
}
