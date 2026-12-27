package com.smart.member.controller.internal;

import com.smart.common.api.ApiResponse;
import com.smart.member.controller.response.AddressResponse;
import com.smart.member.controller.response.MemberProfileResponse;
import com.smart.member.service.MemberAddressService;
import com.smart.member.service.MemberAuthService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/members")
public class InternalMemberController {

    private final MemberAddressService memberAddressService;
    private final MemberAuthService memberAuthService;

    public InternalMemberController(MemberAddressService memberAddressService, MemberAuthService memberAuthService) {
        this.memberAddressService = memberAddressService;
        this.memberAuthService = memberAuthService;
    }

    @GetMapping("/{memberId}/profile")
    public ApiResponse<MemberProfileResponse> getProfile(@PathVariable Long memberId) {
        return ApiResponse.success(memberAuthService.getCurrentMember(memberId));
    }

    @GetMapping("/{memberId}/addresses/{addressId}")
    public AddressResponse getAddress(@PathVariable Long memberId, @PathVariable Long addressId) {
        return memberAddressService.getForOrder(memberId, addressId);
    }
}
