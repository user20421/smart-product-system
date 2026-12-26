package com.smart.system.controller.response;

public record LoginResponse(
        String tokenType,
        String accessToken,
        long expiresIn,
        UserProfileResponse user
) {
}
