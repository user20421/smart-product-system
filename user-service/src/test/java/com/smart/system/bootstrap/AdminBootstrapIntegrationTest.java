package com.smart.system.bootstrap;

import com.smart.common.test.MySqlTestSupport;
import com.smart.system.infrastructure.po.SystemUserEntity;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = AdminBootstrapIntegrationTest.DatabaseConfiguration.class)
class AdminBootstrapIntegrationTest extends MySqlTestSupport {

    @Autowired
    private AdminBootstrapService bootstrapService;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void shouldCreateAdministratorOnceWithHashedPassword() {
        assertTrue(bootstrapService.bootstrap("admin", "Strong-Admin-2027!"));
        assertFalse(bootstrapService.bootstrap("admin", "Strong-Admin-2027!"));
        SystemUserEntity user = jdbcTemplate.queryForObject("SELECT * FROM sys_user WHERE username='admin'", (result, row) -> {
            SystemUserEntity entity = new SystemUserEntity();
            entity.setPasswordHash(result.getString("password_hash"));
            return entity;
        });
        assertTrue(new BCryptPasswordEncoder().matches("Strong-Admin-2027!", user.getPasswordHash()));
        assertFalse(user.getPasswordHash().contains("Strong-Admin-2027!"));
        assertThrows(IllegalArgumentException.class, () -> bootstrapService.bootstrap("other", "short"));
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan("com.smart")
    @Import(AdminBootstrapService.class)
    @ImportAutoConfiguration({
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            JdbcTemplateAutoConfiguration.class,
            FlywayAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class,
            com.smart.common.mybatis.MybatisPlusAutoConfiguration.class
    })
    static class DatabaseConfiguration {
    }
}
