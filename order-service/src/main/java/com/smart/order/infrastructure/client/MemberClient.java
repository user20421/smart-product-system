package com.smart.order.infrastructure.client;

import com.smart.order.infrastructure.client.dto.AddressDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "member-service", path = "/api/internal/members")
public interface MemberClient {

    @GetMapping("/{memberId}/addresses/{addressId}")
    AddressDTO getAddress(@PathVariable("memberId") Long memberId, @PathVariable("addressId") Long addressId);
}
