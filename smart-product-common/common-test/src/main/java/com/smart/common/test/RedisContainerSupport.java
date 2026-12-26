package com.smart.common.test;

import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

@IntegrationTest
public abstract class RedisContainerSupport {

    protected static final int REDIS_PORT = 6379;

    @Container
    protected static final GenericContainer<?> REDIS = new GenericContainer<>(DockerImageName.parse("redis:7.4.12"))
            .withExposedPorts(REDIS_PORT)
            .withLabel("com.smart.test-resource", "integration");
}
