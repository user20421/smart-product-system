package com.smart.member.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.member.controller.request.AddressCreateRequest;
import com.smart.member.controller.request.AddressUpdateRequest;
import com.smart.member.controller.response.AddressResponse;
import com.smart.member.infrastructure.mapper.MemberAddressMapper;
import com.smart.member.infrastructure.mapper.MemberMapper;
import com.smart.member.infrastructure.po.MemberAddressEntity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MemberAddressService {

    private final MemberAddressMapper memberAddressMapper;
    private final MemberMapper memberMapper;

    public MemberAddressService(MemberAddressMapper memberAddressMapper, MemberMapper memberMapper) {
        this.memberAddressMapper = memberAddressMapper;
        this.memberMapper = memberMapper;
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(Long memberId) {
        return memberAddressMapper.selectList(
                        Wrappers.lambdaQuery(MemberAddressEntity.class)
                                .eq(MemberAddressEntity::getMemberId, memberId)
                                .orderByDesc(MemberAddressEntity::getIsDefault)
                                .orderByDesc(MemberAddressEntity::getUpdatedAt)
                ).stream()
                .map(AddressResponse::fromEntity)
                .toList();
    }

    @Transactional(rollbackFor = Exception.class)
    public AddressResponse create(Long memberId, AddressCreateRequest request) {
        validateMember(memberId);
        boolean hasAddress = memberAddressMapper.exists(
                Wrappers.lambdaQuery(MemberAddressEntity.class).eq(MemberAddressEntity::getMemberId, memberId)
        );
        boolean isDefault = !hasAddress || Boolean.TRUE.equals(request.isDefault());
        if (isDefault) {
            memberAddressMapper.clearDefault(memberId);
        }

        MemberAddressEntity entity = new MemberAddressEntity();
        entity.setId(IdWorker.getId());
        entity.setMemberId(memberId);
        entity.setReceiverName(request.receiverName().trim());
        entity.setReceiverPhone(request.receiverPhone().trim());
        entity.setProvince(request.province().trim());
        entity.setCity(request.city().trim());
        entity.setDistrict(request.district().trim());
        entity.setDetail(request.detail().trim());
        entity.setIsDefault(isDefault);
        entity.setVersion(0);
        entity.setDeleted(0);
        memberAddressMapper.insert(entity);
        return AddressResponse.fromEntity(getOwnedAddress(entity.getId(), memberId));
    }

    @Transactional(rollbackFor = Exception.class)
    public AddressResponse update(Long memberId, Long addressId, AddressUpdateRequest request) {
        MemberAddressEntity entity = getOwnedAddress(addressId, memberId);
        if (Boolean.TRUE.equals(request.isDefault())) {
            memberAddressMapper.clearDefault(memberId);
        }
        entity.setReceiverName(request.receiverName().trim());
        entity.setReceiverPhone(request.receiverPhone().trim());
        entity.setProvince(request.province().trim());
        entity.setCity(request.city().trim());
        entity.setDistrict(request.district().trim());
        entity.setDetail(request.detail().trim());
        entity.setIsDefault(Boolean.TRUE.equals(request.isDefault()));
        entity.setVersion(request.version());
        if (memberAddressMapper.updateById(entity) == 0) {
            throw new BusinessException("ADDRESS_VERSION_CONFLICT", "地址已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }
        return AddressResponse.fromEntity(getOwnedAddress(addressId, memberId));
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long memberId, Long addressId) {
        getOwnedAddress(addressId, memberId);
        memberAddressMapper.deleteById(addressId);
    }

    @Transactional(rollbackFor = Exception.class)
    public AddressResponse setDefault(Long memberId, Long addressId) {
        MemberAddressEntity entity = getOwnedAddress(addressId, memberId);
        memberAddressMapper.clearDefault(memberId);
        entity.setIsDefault(true);
        memberAddressMapper.updateById(entity);
        return AddressResponse.fromEntity(getOwnedAddress(addressId, memberId));
    }

    @Transactional(readOnly = true)
    public AddressResponse getForOrder(Long memberId, Long addressId) {
        return AddressResponse.fromEntity(getOwnedAddress(addressId, memberId));
    }

    private MemberAddressEntity getOwnedAddress(Long addressId, Long memberId) {
        MemberAddressEntity entity = memberAddressMapper.selectOne(
                Wrappers.lambdaQuery(MemberAddressEntity.class)
                        .eq(MemberAddressEntity::getId, addressId)
                        .eq(MemberAddressEntity::getMemberId, memberId)
        );
        if (entity == null) {
            throw new BusinessException("ADDRESS_NOT_FOUND", "收货地址不存在", HttpStatus.NOT_FOUND);
        }
        return entity;
    }

    private void validateMember(Long memberId) {
        if (!memberMapper.exists(Wrappers.lambdaQuery(com.smart.member.infrastructure.po.MemberEntity.class)
                .eq(com.smart.member.infrastructure.po.MemberEntity::getId, memberId))) {
            throw new BusinessException("MEMBER_NOT_FOUND", "会员不存在", HttpStatus.NOT_FOUND);
        }
    }
}
