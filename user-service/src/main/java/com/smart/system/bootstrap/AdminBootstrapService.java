package com.smart.system.bootstrap;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.smart.system.infrastructure.mapper.AdminBootstrapMapper;
import com.smart.system.infrastructure.mapper.SystemUserMapper;
import com.smart.system.infrastructure.po.SystemUserEntity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

@Service
public class AdminBootstrapService {

    private final SystemUserMapper userMapper;
    private final AdminBootstrapMapper bootstrapMapper;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    public AdminBootstrapService(SystemUserMapper userMapper, AdminBootstrapMapper bootstrapMapper) {
        this.userMapper = userMapper;
        this.bootstrapMapper = bootstrapMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean bootstrap(String username, String password) {
        if (username == null || !username.matches("[A-Za-z0-9_.-]{3,64}")) {
            throw new IllegalArgumentException("管理员用户名格式不正确");
        }
        if (password == null || password.length() < 12 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException("管理员初始密码须为 12 到 72 个 UTF-8 字节");
        }
        if (userMapper.selectCount(Wrappers.lambdaQuery(SystemUserEntity.class)) > 0) {
            return false;
        }
        SystemUserEntity user = new SystemUserEntity();
        user.setId(1L);
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setNickname("系统管理员");
        user.setStatus(com.smart.system.domain.enums.UserStatus.ENABLED);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        user.setCreatedBy(0L);
        user.setUpdatedBy(0L);
        user.setVersion(0);
        user.setDeleted(0);
        userMapper.insert(user);
        bootstrapMapper.insertRole();
        bootstrapMapper.insertPermission();
        bootstrapMapper.linkRole();
        bootstrapMapper.linkPermission();
        return true;
    }
}
