package com.smart.common.test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public final class NacosTestResource implements AutoCloseable {

    private static final String GROUP_PREFIX = "IT_";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final AtomicBoolean STALE_CLEANED = new AtomicBoolean();

    private final GenericContainer<?> container;
    private final HttpClient httpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String serverAddr;
    private final String namespace;
    private final String group;
    private final Set<ConfigKey> configs = new LinkedHashSet<>();

    NacosTestResource(String runId, boolean isolated) {
        group = GROUP_PREFIX + runId;
        if (isolated) {
            int httpPort = findAvailableNacosPort();
            int grpcPort = httpPort + 1000;
            container = new GenericContainer<>(DockerImageName.parse("nacos/nacos-server:v2.5.5"))
                    .withEnv("MODE", "standalone")
                    .withEnv("NACOS_AUTH_ENABLE", "false")
                    .withEnv("JVM_XMS", "256m")
                    .withEnv("JVM_XMX", "256m")
                    .withEnv("JVM_XMN", "128m")
                    .withExposedPorts(8848, 9848)
                    .withCreateContainerCmdModifier(command -> bindNacosPorts(command, httpPort, grpcPort))
                    .waitingFor(Wait.forHttp("/nacos/v1/console/health/readiness").forStatusCode(200))
                    .withLabel("com.smart.test-resource", "integration");
            container.start();
            serverAddr = container.getHost() + ":" + container.getMappedPort(8848);
            namespace = "";
        } else {
            container = null;
            serverAddr = TestResources.config("TEST_NACOS_SERVER_ADDR", TestResources.config("NACOS_SERVER_ADDR", "127.0.0.1:8848"));
            namespace = TestResources.config("TEST_NACOS_NAMESPACE", TestResources.config("NACOS_NAMESPACE", ""));
            try {
                cleanupStaleResources();
            } catch (Exception exception) {
                throw new IllegalStateException("Cannot clean stale Nacos test configurations", exception);
            }
        }
    }

    public String serverAddr() {
        return serverAddr;
    }

    public String namespace() {
        return namespace;
    }

    public String group() {
        return group;
    }

    public void publish(String dataId, String content) {
        String body = formValue("dataId", dataId)
                + "&" + formValue("group", group)
                + "&" + formValue("type", "json")
                + "&" + formValue("content", content);
        if (!namespace.isEmpty()) {
            body += "&" + formValue("tenant", namespace);
        }
        try {
            HttpResponse<String> response = httpClient.send(
                    requestBuilder("/nacos/v1/cs/configs")
                            .header("Content-Type", "application/x-www-form-urlencoded")
                            .POST(HttpRequest.BodyPublishers.ofString(body))
                            .build(),
                    HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() != 200 || !response.body().contains("true")) {
                throw new IllegalStateException("Cannot publish Nacos test configuration: " + response.body());
            }
            configs.add(new ConfigKey(dataId, group));
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot publish Nacos test configuration", exception);
        }
    }

    @Override
    public void close() throws Exception {
        Exception failure = null;
        for (ConfigKey config : configs) {
            try {
                deleteConfig(config.dataId(), config.group());
            } catch (Exception exception) {
                if (failure == null) {
                    failure = exception;
                } else {
                    failure.addSuppressed(exception);
                }
            }
        }
        configs.clear();
        if (container != null) {
            container.close();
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
            String path = "/nacos/v1/cs/configs?search=blur&dataId=&group=" + formValue(GROUP_PREFIX) + "&pageNo=1&pageSize=1000";
            if (!namespace.isEmpty()) {
                path += "&tenant=" + formValue(namespace);
            }
            HttpResponse<String> response = httpClient.send(
                    requestBuilder(path).GET().build(), HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Cannot list Nacos test configurations: " + response.body());
            }
            JsonNode configs = OBJECT_MAPPER.readTree(response.body()).path("pageItems");
            for (JsonNode config : configs) {
                String configGroup = config.path("group").asText();
                if (configGroup.startsWith(GROUP_PREFIX)
                        && TestResources.isStaleRunId(configGroup.substring(GROUP_PREFIX.length()))) {
                    deleteConfig(config.path("dataId").asText(), configGroup);
                }
            }
        } catch (Exception exception) {
            STALE_CLEANED.set(false);
            throw exception;
        }
    }

    private void deleteConfig(String dataId, String configGroup) throws Exception {
        String path = "/nacos/v1/cs/configs?dataId=" + formValue(dataId) + "&group=" + formValue(configGroup);
        if (!namespace.isEmpty()) {
            path += "&tenant=" + formValue(namespace);
        }
        HttpResponse<String> response = httpClient.send(
                requestBuilder(path).DELETE().build(), HttpResponse.BodyHandlers.ofString()
        );
        if (response.statusCode() != 404 && (response.statusCode() < 200 || response.statusCode() >= 300)) {
            throw new IllegalStateException("Cannot delete Nacos test configuration: " + response.body());
        }
    }

    private HttpRequest.Builder requestBuilder(String path) {
        return HttpRequest.newBuilder(URI.create("http://" + serverAddr + path)).timeout(Duration.ofSeconds(10));
    }

    private static void bindNacosPorts(CreateContainerCmd command, int httpPort, int grpcPort) {
        command.getHostConfig().withPortBindings(
                new PortBinding(Ports.Binding.bindPort(httpPort), new ExposedPort(8848)),
                new PortBinding(Ports.Binding.bindPort(grpcPort), new ExposedPort(9848))
        );
    }

    private static int findAvailableNacosPort() {
        for (int attempt = 0; attempt < 20; attempt++) {
            try (ServerSocket http = new ServerSocket(0)) {
                int port = http.getLocalPort();
                try (ServerSocket grpc = new ServerSocket(port + 1000)) {
                    return port;
                }
            } catch (IOException ignored) {
            }
        }
        throw new IllegalStateException("Cannot find a free Nacos HTTP/gRPC port pair");
    }

    private static String formValue(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String formValue(String name, String value) {
        return formValue(name) + "=" + formValue(value);
    }

    private record ConfigKey(String dataId, String group) {
    }
}
