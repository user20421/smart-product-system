package com.smart.member.infrastructure;

import com.smart.common.test.MySqlContainerSupport;
import com.smart.member.domain.enums.MemberStatus;
import com.smart.member.infrastructure.mapper.MemberMapper;
import com.smart.member.infrastructure.po.MemberEntity;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceTransactionManagerAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Configuration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest(classes = MemberDatabaseIntegrationTest.DatabaseConfiguration.class)
class MemberDatabaseIntegrationTest extends MySqlContainerSupport {

    @Autowired
    private MemberMapper memberMapper;
    @Autowired
    private Flyway flyway;

    @Test
    void shouldMigrateSchemaAndCrudMember() {
        MemberEntity member = new MemberEntity();
        member.setUsername("integration_member");
        member.setPhone("13900000001");
        member.setPasswordHash("integration-password-hash");
        member.setNickname("集成测试会员");
        member.setStatus(MemberStatus.ENABLED);
        member.setVersion(0);
        member.setDeleted(0);
        memberMapper.insert(member);

        MemberEntity saved = memberMapper.selectById(member.getId());
        assertNotNull(saved);
        assertEquals("集成测试会员", saved.getNickname());
        assertNotNull(saved.getCreatedAt());
        assertEquals("4", flyway.info().current().getVersion().getVersion());

        saved.setNickname("已更新的测试会员");
        memberMapper.updateById(saved);
        assertEquals("已更新的测试会员", memberMapper.selectById(member.getId()).getNickname());

        memberMapper.deleteById(member.getId());
        assertNull(memberMapper.selectById(member.getId()));
    }

    @Configuration(proxyBeanMethods = false)
    @MapperScan("com.smart.member.infrastructure.mapper")
    @ImportAutoConfiguration({
            DataSourceAutoConfiguration.class,
            DataSourceTransactionManagerAutoConfiguration.class,
            FlywayAutoConfiguration.class,
            com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class,
            com.smart.common.mybatis.MybatisPlusAutoConfiguration.class
    })
    static class DatabaseConfiguration {
    }
}
