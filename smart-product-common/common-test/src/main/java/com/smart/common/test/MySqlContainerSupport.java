package com.smart.common.test;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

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
public abstract class MySqlContainerSupport {

    @Container
    protected static final MySQLContainer MYSQL = new MySQLContainer(DockerImageName.parse("mysql:8.4.13"))
            .withDatabaseName("smart_product_test")
            .withUsername("test")
            .withPassword("test")
            .withLabel("com.smart.test-resource", "integration");

    @DynamicPropertySource
    static void mysqlProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }
}
