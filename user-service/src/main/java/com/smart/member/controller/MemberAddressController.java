package com.smart.member.controller;

import com.smart.common.api.ApiResponse;
import com.smart.member.controller.request.AddressCreateRequest;
import com.smart.member.controller.request.AddressUpdateRequest;
import com.smart.member.controller.response.AddressResponse;
import com.smart.member.service.MemberAddressService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/member/addresses")
public class MemberAddressController {

    private final MemberAddressService memberAddressService;

    public MemberAddressController(MemberAddressService memberAddressService) {
        this.memberAddressService = memberAddressService;
    }

    @GetMapping
    public ApiResponse<List<AddressResponse>> list(@RequestHeader("X-User-Id") Long memberId) {
        return ApiResponse.success(memberAddressService.list(memberId));
    }

    @PostMapping
    public ApiResponse<AddressResponse> create(
            @RequestHeader("X-User-Id") Long memberId,
            @Valid @RequestBody AddressCreateRequest request
    ) {
        return ApiResponse.success(memberAddressService.create(memberId, request));
    }

    @PutMapping("/{id}")
    public ApiResponse<AddressResponse> update(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id,
            @Valid @RequestBody AddressUpdateRequest request
    ) {
        return ApiResponse.success(memberAddressService.update(memberId, id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        memberAddressService.delete(memberId, id);
        return ApiResponse.success(null);
    }

    @PostMapping("/{id}/default")
    public ApiResponse<AddressResponse> setDefault(
            @RequestHeader("X-User-Id") Long memberId,
            @PathVariable Long id
    ) {
        return ApiResponse.success(memberAddressService.setDefault(memberId, id));
    }
}
