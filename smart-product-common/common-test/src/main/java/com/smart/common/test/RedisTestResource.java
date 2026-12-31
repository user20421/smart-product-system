package com.smart.common.test;

import io.lettuce.core.KeyScanCursor;
import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisURI;
import io.lettuce.core.ScanArgs;
import io.lettuce.core.ScanCursor;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RedisTestResource implements AutoCloseable {

    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();
    private static final String DEFAULT_ISOLATED_PASSWORD = "Integration@123456";

    private final GenericContainer<?> container;
    private final RedisClient client;
    private final String host;
    private final int port;
    private final String password;
    private final int database;
    private final String keyPrefix;

    RedisTestResource(String runId, boolean isolated) {
        keyPrefix = "it:" + runId + ":";
        if (isolated) {
            password = TestResources.config("TEST_REDIS_PASSWORD", DEFAULT_ISOLATED_PASSWORD);
            container = new GenericContainer<>(DockerImageName.parse("redis:7.4.12"))
                    .withCommand("redis-server", "--requirepass", password)
                    .withExposedPorts(6379)
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            host = container.getHost();
            port = container.getMappedPort(6379);
            database = 0;
        } else {
            container = null;
            host = TestResources.config("TEST_REDIS_HOST", TestResources.config("REDIS_HOST", "127.0.0.1"));
            port = Integer.parseInt(TestResources.config("TEST_REDIS_PORT", TestResources.config("REDIS_PORT", "6379")));
            password = TestResources.config("TEST_REDIS_PASSWORD", TestResources.config("REDIS_PASSWORD", "Redis@123456"));
            database = Integer.parseInt(TestResources.config("TEST_REDIS_DATABASE", "15"));
        }
        RedisURI.Builder uriBuilder = RedisURI.builder().withHost(host).withPort(port).withDatabase(database);
        if (!password.isEmpty()) {
            uriBuilder.withPassword(password);
        }
        client = RedisClient.create(uriBuilder.build());
        client.setDefaultTimeout(Duration.ofSeconds(5));
        try {
            if (container == null) {
                cleanupStaleResources();
            }
            clear();
        } catch (RuntimeException exception) {
            client.shutdown();
            if (container != null) {
                container.close();
            }
            throw exception;
        }
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String password() {
        return password;
    }

    public int database() {
        return database;
    }

    public String keyPrefix() {
        return keyPrefix;
    }

    public String key(String suffix) {
        return keyPrefix + suffix;
    }

    public StatefulRedisConnection<String, String> connect() {
        return client.connect();
    }

    public void clear() {
        deleteMatching(keyPrefix + "*", false);
    }

    @Override
    public void close() {
        try {
            clear();
        } finally {
            client.shutdown();
            if (container != null) {
                container.close();
            }
        }
    }

    private void cleanupStaleResources() {
        if (!STALE_CLEANED.compareAndSet(false, true)) {
            return;
        }
        try {
            deleteMatching("it:*", true);
        } catch (RuntimeException exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private void deleteMatching(String pattern, boolean staleOnly) {
        try (StatefulRedisConnection<String, String> connection = connect()) {
            RedisCommands<String, String> commands = connection.sync();
            ScanCursor cursor = ScanCursor.INITIAL;
            do {
                KeyScanCursor<String> page = commands.scan(cursor, ScanArgs.Builder.matches(pattern).limit(500));
                List<String> keys = page.getKeys().stream()
                        .filter(key -> !staleOnly || isStaleKey(key))
                        .toList();
                if (!keys.isEmpty()) {
                    commands.del(keys.toArray(String[]::new));
                }
                cursor = page;
            } while (!cursor.isFinished());
        }
    }

    private boolean isStaleKey(String key) {
        String[] parts = key.split(":", 3);
        return parts.length == 3 && TestResources.isStaleRunId(parts[1]);
    }
}
