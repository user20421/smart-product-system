package com.smart.member.controller.response;

public record MemberLoginResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        MemberProfileResponse user
) {
}
