package com.smart.user.api;

import com.smart.user.api.dto.AddressDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-service", path = "/api/internal/members", configuration = UserApiConfiguration.class)
public interface UserClient {

    @GetMapping("/{memberId}/addresses/{addressId}")
    AddressDTO getAddress(@PathVariable("memberId") Long memberId, @PathVariable("addressId") Long addressId);
}
