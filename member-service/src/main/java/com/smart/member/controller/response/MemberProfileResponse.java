package com.smart.member.controller.response;

import com.smart.member.domain.enums.MemberStatus;

public record MemberProfileResponse(
        Long id,
        String username,
        String phone,
        String nickname,
        MemberStatus status,
        Integer version
) {
}
