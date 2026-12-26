package com.smart.system.controller.response;

import java.util.List;

public record UserProfileResponse(
        Long id,
        String username,
        String nickname,
        List<String> roles,
        List<String> permissions
) {
}
