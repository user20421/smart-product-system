package com.smart.member.controller;

import com.smart.common.api.ApiResponse;
import com.smart.member.controller.request.MemberLoginRequest;
import com.smart.member.controller.request.RegisterRequest;
import com.smart.member.controller.response.MemberLoginResponse;
import com.smart.member.service.MemberAuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/member/auth")
public class MemberAuthController {

    private final MemberAuthService memberAuthService;

    public MemberAuthController(MemberAuthService memberAuthService) {
        this.memberAuthService = memberAuthService;
    }

    @PostMapping("/register")
    public ApiResponse<MemberLoginResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponse.success(memberAuthService.register(request));
    }

    @PostMapping("/login")
    public ApiResponse<MemberLoginResponse> login(@Valid @RequestBody MemberLoginRequest request) {
        return ApiResponse.success(memberAuthService.login(request));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        memberAuthService.logout(authorization);
        return ApiResponse.success(null);
    }
}
