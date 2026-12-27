package com.smart.common.test;

import io.lettuce.core.api.StatefulRedisConnection;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@IntegrationTest
class SharedResourceLifecycleTest {

    private static RedisTestResource redis;

    @BeforeAll
    static void setUpResources() {
        redis = TestResources.redis();
    }

    @Test
    void shouldExposeLiveRedisWithIsolatedKeyPrefix() {
        String key = redis.key("lifecycle");
        try (StatefulRedisConnection<String, String> connection = redis.connect()) {
            assertEquals("PONG", connection.sync().ping());
            connection.sync().set(key, "ready");
            assertEquals("ready", connection.sync().get(key));
        }
        assertTrue(key.startsWith("it:" + TestResources.runId() + ":"));
    }

    @Test
    void shouldReuseResourcesWithinTestClass() {
        assertSame(redis, TestResources.redis());
    }
}
