package com.smart.common.test;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

public final class TestResources {

    private static final ThreadLocal<TestResourceLease> CURRENT = new InheritableThreadLocal<>();

    private TestResources() {
    }

    public static MySqlTestResource mysql() {
        return resource(MySqlTestResource.class, () -> new MySqlTestResource(runId(), useTestcontainers()));
    }

    public static RedisTestResource redis() {
        return resource(RedisTestResource.class, () -> new RedisTestResource(runId(), useTestcontainers()));
    }

    public static RabbitMqTestResource rabbitMq() {
        return resource(RabbitMqTestResource.class, () -> new RabbitMqTestResource(runId(), useTestcontainers()));
    }

    public static ElasticsearchTestResource elasticsearch() {
        return resource(ElasticsearchTestResource.class, () -> new ElasticsearchTestResource(runId(), useTestcontainers()));
    }

    public static NacosTestResource nacos() {
        return resource(NacosTestResource.class, () -> new NacosTestResource(runId(), useTestcontainers()));
    }

    public static <T extends AutoCloseable> T manage(T resource) {
        current().resources.add(resource);
        return resource;
    }

    public static String runId() {
        return current().runId;
    }

    public static String bucketRunId() {
        return runId().replace('_', '-');
    }

    public static boolean useTestcontainers() {
        return current().isolated;
    }

    public static boolean storageEnabled() {
        return useTestcontainers() || booleanConfig("STORAGE_ENABLED", false);
    }

    public static boolean elasticsearchEnabled() {
        return useTestcontainers() || "elasticsearch".equalsIgnoreCase(config("SEARCH_BACKEND", "mysql"));
    }

    public static int availablePort() {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        } catch (IOException exception) {
            throw new IllegalStateException("Cannot find an available port", exception);
        }
    }

    public static boolean isStaleRunId(String runId) {
        int separator = runId.indexOf('_');
        if (separator < 0) {
            separator = runId.indexOf('-');
        }
        if (separator < 1) {
            return false;
        }
        try {
            long createdAt = Long.parseLong(runId.substring(0, separator));
            long staleAfter = Long.parseLong(config("TEST_STALE_RESOURCE_HOURS", "24"));
            return Instant.now().getEpochSecond() - createdAt > Duration.ofHours(staleAfter).toSeconds();
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    static String config(String name, String defaultValue) {
        String value = System.getProperty(name);
        if (value == null || value.isBlank()) {
            value = System.getenv(name);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }

    static boolean booleanConfig(String name, boolean defaultValue) {
        String value = config(name, null);
        return value == null ? defaultValue : Boolean.parseBoolean(value);
    }

    static void activate(TestResourceLease lease) {
        if (CURRENT.get() != null) {
            throw new IllegalStateException("A test resource lease is already active on this thread");
        }
        CURRENT.set(lease);
    }

    static void deactivate() throws Exception {
        TestResourceLease lease = current();
        try {
            lease.close();
        } finally {
            CURRENT.remove();
        }
    }

    private static <T extends AutoCloseable> T resource(Class<T> type, Supplier<T> factory) {
        return current().resource(type, factory);
    }

    private static TestResourceLease current() {
        TestResourceLease lease = CURRENT.get();
        if (lease == null) {
            throw new IllegalStateException("No active test resource lease; use @IntegrationTest on the test class");
        }
        return lease;
    }
}

final class TestResourceLease implements AutoCloseable {

    final String runId = Instant.now().getEpochSecond() + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    final boolean isolated = "testcontainers".equalsIgnoreCase(TestResources.config("TEST_RESOURCE_MODE", "shared"));
    final List<AutoCloseable> resources = new ArrayList<>();

    synchronized <T extends AutoCloseable> T resource(Class<T> type, Supplier<T> factory) {
        for (AutoCloseable resource : resources) {
            if (type.isInstance(resource)) {
                return type.cast(resource);
            }
        }
        T resource = factory.get();
        resources.add(resource);
        return resource;
    }

    @Override
    public void close() throws Exception {
        Exception failure = null;
        synchronized (this) {
            for (int index = resources.size() - 1; index >= 0; index--) {
                try {
                    resources.get(index).close();
                } catch (Exception exception) {
                    if (failure == null) {
                        failure = exception;
                    } else {
                        failure.addSuppressed(exception);
                    }
                }
            }
            resources.clear();
        }
        if (failure != null) {
            throw failure;
        }
    }
}
