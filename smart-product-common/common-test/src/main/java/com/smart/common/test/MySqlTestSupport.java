package com.smart.common.test;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;

@IntegrationTest
@TestPropertySource(properties = {
        "spring.profiles.active=test",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "spring.cloud.sentinel.enabled=false",
        "spring.cloud.circuitbreaker.sentinel.enabled=false",
        "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver",
        "spring.flyway.enabled=true",
        "spring.flyway.locations=classpath:db/migration",
        "spring.flyway.validate-on-migrate=true",
        "mybatis-plus.configuration.map-underscore-to-camel-case=true",
        "mybatis-plus.global-config.banner=false",
        "mybatis-plus.global-config.db-config.id-type=assign_id",
        "mybatis-plus.global-config.db-config.logic-delete-field=deleted",
        "mybatis-plus.global-config.db-config.logic-delete-value=1",
        "mybatis-plus.global-config.db-config.logic-not-delete-value=0"
})
public abstract class MySqlTestSupport {

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> TestResources.mysql().jdbcUrl());
        registry.add("spring.datasource.username", () -> TestResources.mysql().username());
        registry.add("spring.datasource.password", () -> TestResources.mysql().password());
        registry.add("spring.data.redis.host", () -> TestResources.redis().host());
        registry.add("spring.data.redis.port", () -> TestResources.redis().port());
        registry.add("spring.data.redis.password", () -> TestResources.redis().password());
        registry.add("spring.data.redis.database", () -> TestResources.redis().database());
        registry.add("promotion.cache-prefix", () -> TestResources.redis().keyPrefix() + "promotion:window:");
        registry.add("catalog.public-cache-prefix", () -> TestResources.redis().keyPrefix() + "catalog:public:");
        registry.add("search.count-key-prefix", () -> TestResources.redis().keyPrefix() + "search:count:");
        registry.add("storage.enabled", () -> false);
    }
}
