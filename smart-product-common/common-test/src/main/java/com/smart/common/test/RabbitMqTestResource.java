package com.smart.common.test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

public final class RabbitMqTestResource implements AutoCloseable {

    private static final String VHOST_PREFIX = "it-";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();

    private final RabbitMQContainer container;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String managementUri;
    private final String authorization;
    private final String host;
    private final int port;
    private final String username;
    private final String password;
    private final String virtualHost;

    RabbitMqTestResource(String runId, boolean isolated) {
        if (isolated) {
            container = new RabbitMQContainer(DockerImageName.parse("rabbitmq:4.1.8-management"))
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            host = container.getHost();
            port = container.getAmqpPort();
            username = "guest";
            password = "guest";
            virtualHost = "/";
            managementUri = null;
            authorization = null;
        } else {
            container = null;
            host = TestResources.config("TEST_RABBITMQ_HOST", TestResources.config("RABBITMQ_HOST", "127.0.0.1"));
            port = Integer.parseInt(TestResources.config("TEST_RABBITMQ_PORT", TestResources.config("RABBITMQ_PORT", "5672")));
            virtualHost = VHOST_PREFIX + runId;
            username = virtualHost;
            password = UUID.randomUUID().toString();
            managementUri = TestResources.config("TEST_RABBITMQ_MANAGEMENT_URI", "http://127.0.0.1:15672").replaceAll("/+$", "");
            String adminUser = TestResources.config("TEST_RABBITMQ_ADMIN_USER", TestResources.config("RABBITMQ_USER", "smart_admin"));
            String adminPassword = TestResources.config("TEST_RABBITMQ_ADMIN_PASSWORD", TestResources.config("RABBITMQ_PASSWORD", "Rabbit@123456"));
            authorization = "Basic " + Base64.getEncoder().encodeToString((adminUser + ":" + adminPassword).getBytes(StandardCharsets.UTF_8));
            try {
                cleanupStaleResources();
                createSharedResources();
            } catch (Exception exception) {
                try {
                    closeSharedResources();
                } catch (Exception cleanupFailure) {
                    exception.addSuppressed(cleanupFailure);
                }
                throw new IllegalStateException("Cannot initialize isolated RabbitMQ test resources", exception);
            }
        }
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public String virtualHost() {
        return virtualHost;
    }

    @Override
    public void close() throws Exception {
        if (container != null) {
            container.close();
        } else {
            closeSharedResources();
        }
    }

    private void createSharedResources() throws Exception {
        request("PUT", "/api/vhosts/" + path(virtualHost), null);
        request("PUT", "/api/users/" + path(username), OBJECT_MAPPER.writeValueAsString(Map.of(
                "password", password,
                "tags", ""
        )));
        request("PUT", "/api/permissions/" + path(virtualHost) + "/" + path(username), OBJECT_MAPPER.writeValueAsString(Map.of(
                "configure", ".*",
                "write", ".*",
                "read", ".*"
        )));
    }

    private void closeSharedResources() throws Exception {
        Exception failure = null;
        try {
            deleteResource("/api/vhosts/" + path(virtualHost));
        } catch (Exception exception) {
            failure = exception;
        }
        try {
            deleteResource("/api/users/" + path(username));
        } catch (Exception exception) {
            if (failure == null) {
                failure = exception;
            } else {
                failure.addSuppressed(exception);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    private void cleanupStaleResources() throws Exception {
        if (!STALE_CLEANED.compareAndSet(false, true)) {
            return;
        }
        try {
            JsonNode vhosts = OBJECT_MAPPER.readTree(request("GET", "/api/vhosts", null));
            for (JsonNode vhost : vhosts) {
                String name = vhost.path("name").asText();
                if (name.startsWith(VHOST_PREFIX)
                        && TestResources.isStaleRunId(name.substring(VHOST_PREFIX.length()))) {
                    deleteResource("/api/vhosts/" + path(name));
                    deleteResource("/api/users/" + path(name));
                }
            }
        } catch (Exception exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private void deleteResource(String path) throws Exception {
        HttpRequest request = requestBuilder(path).DELETE().build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
            throw new IllegalStateException("Cannot delete RabbitMQ test resource: " + response.body());
        }
    }

    private String request(String method, String path, String body) throws Exception {
        HttpRequest.BodyPublisher publisher = body == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(body);
        HttpRequest request = requestBuilder(path).method(method, publisher).build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("RabbitMQ management request failed: " + response.body());
        }
        return response.body();
    }

    private HttpRequest.Builder requestBuilder(String path) {
        return HttpRequest.newBuilder(URI.create(managementUri + path))
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", authorization)
                .header("Content-Type", "application/json");
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private String path(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
