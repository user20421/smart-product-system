package com.smart.ai.tool;

import com.smart.user.api.MemberProfileClient;
import org.springframework.stereotype.Service;

@Service
public class MemberProfileService {

    private final MemberProfileClient memberProfileClient;

    public MemberProfileService(MemberProfileClient memberProfileClient) {
        this.memberProfileClient = memberProfileClient;
    }

    public String getUsername(Long memberId) {
        return memberProfileClient.getProfile(memberId).data().username();
    }
}
