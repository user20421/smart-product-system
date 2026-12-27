package com.smart.user.api;

import com.smart.common.api.ApiResponse;
import com.smart.user.api.dto.MemberProfileDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-service", contextId = "memberProfileClient", path = "/api/internal/members", configuration = UserApiConfiguration.class)
public interface MemberProfileClient {

    @GetMapping("/{memberId}/profile")
    ApiResponse<MemberProfileDTO> getProfile(@PathVariable Long memberId);
}
