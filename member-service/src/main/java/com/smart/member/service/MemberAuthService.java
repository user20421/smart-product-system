package com.smart.member.service;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.common.exception.BusinessException;
import com.smart.member.controller.request.MemberLoginRequest;
import com.smart.member.controller.request.ProfileUpdateRequest;
import com.smart.member.controller.request.RegisterRequest;
import com.smart.member.controller.response.MemberLoginResponse;
import com.smart.member.controller.response.MemberProfileResponse;
import com.smart.member.domain.enums.MemberStatus;
import com.smart.member.infrastructure.mapper.MemberMapper;
import com.smart.member.infrastructure.po.MemberEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MemberAuthService {

    private final MemberMapper memberMapper;
    private final MemberTokenService memberTokenService;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public MemberAuthService(MemberMapper memberMapper, MemberTokenService memberTokenService) {
        this.memberMapper = memberMapper;
        this.memberTokenService = memberTokenService;
    }

    @Transactional(rollbackFor = Exception.class)
    public MemberLoginResponse register(RegisterRequest request) {
        if (!request.password().equals(request.confirmPassword())) {
            throw new BusinessException("PASSWORD_MISMATCH", "两次输入的密码不一致", HttpStatus.BAD_REQUEST);
        }
        String username = request.username().trim();
        String phone = request.phone().trim();
        ensureUniqueAccount(username, phone);

        MemberEntity member = new MemberEntity();
        member.setId(IdWorker.getId());
        member.setUsername(username);
        member.setPhone(phone);
        member.setPasswordHash(passwordEncoder.encode(request.password()));
        member.setNickname(request.nickname().trim());
        member.setStatus(MemberStatus.ENABLED);
        member.setVersion(0);
        member.setDeleted(0);
        memberMapper.insert(member);
        return createLoginResponse(member);
    }

    public MemberLoginResponse login(MemberLoginRequest request) {
        String account = request.account().trim();
        MemberEntity member = memberMapper.selectOne(
                Wrappers.lambdaQuery(MemberEntity.class)
                        .and(wrapper -> wrapper
                                .eq(MemberEntity::getUsername, account)
                                .or()
                                .eq(MemberEntity::getPhone, account))
        );
        if (member == null || !passwordEncoder.matches(request.password(), member.getPasswordHash())) {
            throw new BusinessException("INVALID_CREDENTIALS", "用户名、手机号或密码错误", HttpStatus.UNAUTHORIZED);
        }
        validateEnabled(member);
        return createLoginResponse(member);
    }

    public void logout(String authorization) {
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            throw unauthorized();
        }
        try {
            DecodedJWT jwt = memberTokenService.verify(authorization.substring(7));
            memberTokenService.revoke(jwt);
        } catch (JWTVerificationException | IllegalArgumentException exception) {
            throw unauthorized();
        }
    }

    @Transactional(readOnly = true)
    public MemberProfileResponse getCurrentMember(Long memberId) {
        return toProfile(getRequiredEnabledMember(memberId));
    }

    @Transactional(rollbackFor = Exception.class)
    public MemberProfileResponse updateProfile(Long memberId, ProfileUpdateRequest request) {
        MemberEntity member = getRequiredEnabledMember(memberId);
        member.setNickname(request.nickname().trim());
        member.setVersion(request.version());
        if (memberMapper.updateById(member) == 0) {
            throw new BusinessException("MEMBER_VERSION_CONFLICT", "资料已被修改，请刷新后重试", HttpStatus.CONFLICT);
        }
        return toProfile(getRequiredEnabledMember(memberId));
    }

    private MemberLoginResponse createLoginResponse(MemberEntity member) {
        MemberProfileResponse profile = toProfile(member);
        String token = memberTokenService.createToken(profile);
        return new MemberLoginResponse("Bearer", token, memberTokenService.getExpiresSeconds(), profile);
    }

    private MemberProfileResponse toProfile(MemberEntity member) {
        return new MemberProfileResponse(
                member.getId(),
                member.getUsername(),
                member.getPhone(),
                member.getNickname(),
                member.getStatus(),
                member.getVersion()
        );
    }

    private void ensureUniqueAccount(String username, String phone) {
        if (memberMapper.exists(Wrappers.lambdaQuery(MemberEntity.class)
                .eq(MemberEntity::getUsername, username))) {
            throw new BusinessException("MEMBER_USERNAME_EXISTS", "用户名已存在", HttpStatus.CONFLICT);
        }
        if (memberMapper.exists(Wrappers.lambdaQuery(MemberEntity.class)
                .eq(MemberEntity::getPhone, phone))) {
            throw new BusinessException("MEMBER_PHONE_EXISTS", "手机号已注册", HttpStatus.CONFLICT);
        }
    }

    private MemberEntity getRequiredEnabledMember(Long memberId) {
        MemberEntity member = memberMapper.selectById(memberId);
        if (member == null || member.getStatus() != MemberStatus.ENABLED) {
            throw new BusinessException("MEMBER_NOT_FOUND", "会员不存在或已停用", HttpStatus.NOT_FOUND);
        }
        return member;
    }

    private void validateEnabled(MemberEntity member) {
        if (member.getStatus() != MemberStatus.ENABLED) {
            throw new BusinessException("MEMBER_DISABLED", "会员账号已停用", HttpStatus.FORBIDDEN);
        }
    }

    private BusinessException unauthorized() {
        return new BusinessException("UNAUTHORIZED", "登录状态无效或已过期", HttpStatus.UNAUTHORIZED);
    }
}
