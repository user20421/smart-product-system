package com.smart.common.test;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.Container;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContainerLifecycleTest extends RedisContainerSupport {

    private static String containerId;

    @BeforeAll
    static void captureContainerId() {
        containerId = REDIS.getContainerId();
    }

    @Test
    void shouldExposeLiveRedisOnDynamicPort() throws Exception {
        assertTrue(REDIS.isRunning());
        assertTrue(REDIS.getMappedPort(REDIS_PORT) > 0);

        Container.ExecResult result = REDIS.execInContainer("redis-cli", "ping");

        assertEquals(0, result.getExitCode());
        assertEquals("PONG", result.getStdout().trim());
    }

    @Test
    void shouldReuseContainerWithinTestClass() {
        assertEquals(containerId, REDIS.getContainerId());
        assertTrue(REDIS.isRunning());
    }
}
