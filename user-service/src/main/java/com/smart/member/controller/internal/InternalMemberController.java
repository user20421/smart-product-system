package com.smart.member.controller.internal;

import com.smart.member.controller.response.AddressResponse;
import com.smart.member.service.MemberAddressService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/members")
public class InternalMemberController {

    private final MemberAddressService memberAddressService;

    public InternalMemberController(MemberAddressService memberAddressService) {
        this.memberAddressService = memberAddressService;
    }

    @GetMapping("/{memberId}/addresses/{addressId}")
    public AddressResponse getAddress(@PathVariable Long memberId, @PathVariable Long addressId) {
        return memberAddressService.getForOrder(memberId, addressId);
    }
}
