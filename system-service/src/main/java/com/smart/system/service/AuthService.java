package com.smart.system.service;

import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.system.common.exception.BusinessException;
import com.smart.system.controller.request.LoginRequest;
import com.smart.system.controller.response.LoginResponse;
import com.smart.system.controller.response.UserProfileResponse;
import com.smart.system.domain.enums.UserStatus;
import com.smart.system.infrastructure.mapper.SystemUserMapper;
import com.smart.system.infrastructure.po.SystemUserEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AuthService {

    private final SystemUserMapper systemUserMapper;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AuthService(SystemUserMapper systemUserMapper, JwtService jwtService) {
        this.systemUserMapper = systemUserMapper;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        SystemUserEntity user = systemUserMapper.selectOne(
                Wrappers.lambdaQuery(SystemUserEntity.class)
                        .eq(SystemUserEntity::getUsername, request.username().trim())
        );
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(
                    "INVALID_CREDENTIALS",
                    "用户名或密码错误",
                    HttpStatus.UNAUTHORIZED
            );
        }
        validateEnabled(user);

        UserProfileResponse profile = toProfile(user);
        String token = jwtService.createToken(profile);
        return new LoginResponse("Bearer", token, jwtService.getExpiresSeconds(), profile);
    }

    public UserProfileResponse getCurrentUser(String authorization) {
        DecodedJWT jwt = verifyAuthorization(authorization);
        if (!jwtService.isSessionActive(jwt)) {
            throw unauthorized();
        }

        SystemUserEntity user = systemUserMapper.selectById(Long.valueOf(jwt.getSubject()));
        if (user == null || user.getStatus() != UserStatus.ENABLED) {
            throw unauthorized();
        }
        return toProfile(user);
    }

    public void logout(String authorization) {
        DecodedJWT jwt = verifyAuthorization(authorization);
        jwtService.revokeSession(jwt);
    }

    private DecodedJWT verifyAuthorization(String authorization) {
        if (!StringUtils.hasText(authorization) || !authorization.startsWith("Bearer ")) {
            throw unauthorized();
        }
        try {
            return jwtService.verify(authorization.substring(7));
        } catch (JWTVerificationException | IllegalArgumentException exception) {
            throw unauthorized();
        }
    }

    private UserProfileResponse toProfile(SystemUserEntity user) {
        return new UserProfileResponse(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                systemUserMapper.selectRoleCodes(user.getId()),
                systemUserMapper.selectPermissionCodes(user.getId())
        );
    }

    private void validateEnabled(SystemUserEntity user) {
        if (user.getStatus() != UserStatus.ENABLED) {
            throw new BusinessException(
                    "ACCOUNT_DISABLED",
                    "账号已停用",
                    HttpStatus.FORBIDDEN
            );
        }
    }

    private BusinessException unauthorized() {
        return new BusinessException("UNAUTHORIZED", "登录状态无效或已过期", HttpStatus.UNAUTHORIZED);
    }
}
