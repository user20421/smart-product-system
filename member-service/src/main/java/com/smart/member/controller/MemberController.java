package com.smart.member.controller;

import com.smart.common.api.ApiResponse;
import com.smart.member.controller.request.ProfileUpdateRequest;
import com.smart.member.controller.response.MemberProfileResponse;
import com.smart.member.service.MemberAuthService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member")
public class MemberController {

    private final MemberAuthService memberAuthService;

    public MemberController(MemberAuthService memberAuthService) {
        this.memberAuthService = memberAuthService;
    }

    @GetMapping("/me")
    public ApiResponse<MemberProfileResponse> getCurrentMember(
            @RequestHeader("X-User-Id") Long memberId
    ) {
        return ApiResponse.success(memberAuthService.getCurrentMember(memberId));
    }

    @PutMapping("/me")
    public ApiResponse<MemberProfileResponse> updateProfile(
            @RequestHeader("X-User-Id") Long memberId,
            @Valid @RequestBody ProfileUpdateRequest request
    ) {
        return ApiResponse.success(memberAuthService.updateProfile(memberId, request));
    }
}
