package com.smart.user.api.dto;

public record MemberProfileDTO(
        Long id,
        String username,
        String phone,
        String nickname,
        String status,
        Integer version
) {
}
