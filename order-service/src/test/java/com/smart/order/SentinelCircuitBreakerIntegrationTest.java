package com.smart.order;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.smart.common.test.MySqlContainerSupport;
import com.smart.inventory.api.InventoryClient;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.order.support.InventoryStubServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import com.github.dockerjava.api.command.CreateContainerCmd;
import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = OrderServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.cloud.nacos.config.enabled=true",
        "spring.cloud.sentinel.enabled=true",
        "spring.cloud.circuitbreaker.sentinel.enabled=true",
        "spring.cloud.sentinel.transport.port=18719",
        "spring.cloud.sentinel.transport.dashboard=127.0.0.1:1",
        "order.expiration.enabled=false",
        "order.payment-recovery.enabled=false",
        "security.internal.token=integration-internal-token"
})
class SentinelCircuitBreakerIntegrationTest extends MySqlContainerSupport {

    private static final int NACOS_PORT = findAvailableNacosPort();
    private static final int NACOS_GRPC_PORT = NACOS_PORT + 1000;
    private static final InventoryStubServer INVENTORY_STUB = new InventoryStubServer();
    private static final AtomicBoolean RULE_PUBLISHED = new AtomicBoolean();

    @Container
    private static final RabbitMQContainer RABBITMQ = new RabbitMQContainer(
            DockerImageName.parse("rabbitmq:4.1.8-management")
    ).withLabel("com.smart.test-resource", "integration");

    @Container
    private static final GenericContainer<?> NACOS = new GenericContainer<>(
            DockerImageName.parse("nacos/nacos-server:v2.5.5")
    )
            .withEnv("MODE", "standalone")
            .withEnv("NACOS_AUTH_ENABLE", "false")
            .withEnv("JVM_XMS", "256m")
            .withEnv("JVM_XMX", "256m")
            .withEnv("JVM_XMN", "128m")
            .withExposedPorts(8848, 9848)
            .withCreateContainerCmdModifier(SentinelCircuitBreakerIntegrationTest::bindNacosPorts)
            .waitingFor(Wait.forHttp("/nacos/v1/console/health/readiness").forStatusCode(200))
            .withLabel("com.smart.test-resource", "integration");

    @Autowired
    private InventoryClient inventoryClient;

    @DynamicPropertySource
    static void sentinelProperties(DynamicPropertyRegistry registry) {
        publishDegradeRule();
        registry.add("spring.rabbitmq.host", RABBITMQ::getHost);
        registry.add("spring.rabbitmq.port", RABBITMQ::getAmqpPort);
        registry.add("spring.rabbitmq.username", () -> "guest");
        registry.add("spring.rabbitmq.password", () -> "guest");
        registry.add("spring.rabbitmq.virtual-host", () -> "/");
        registry.add("spring.cloud.openfeign.client.config.inventory-service.url", INVENTORY_STUB::getUrl);
        registry.add("spring.cloud.nacos.config.server-addr",
                () -> "127.0.0.1:" + NACOS.getMappedPort(8848));
        registry.add("spring.cloud.sentinel.datasource.degrade.nacos.server-addr",
                () -> "127.0.0.1:" + NACOS.getMappedPort(8848));
    }

    @BeforeEach
    void setUp() {
        INVENTORY_STUB.reset();
    }

    @AfterAll
    static void stopInventoryStub() {
        INVENTORY_STUB.close();
    }

    @Test
    void shouldOpenCircuitAndRecoverAfterTimeWindow() throws Exception {
        INVENTORY_STUB.setFailReservations(true);
        RuntimeException blocked = null;
        for (int attempt = 0; attempt < 10 && blocked == null; attempt++) {
            RuntimeException current = assertThrows(RuntimeException.class, this::reserve);
            if (hasBlockException(current)) {
                blocked = current;
            }
        }
        assertNotNull(blocked);

        long requestsAfterOpen = INVENTORY_STUB.reserveCount();
        assertThrows(RuntimeException.class, this::reserve);
        assertEquals(requestsAfterOpen, INVENTORY_STUB.reserveCount());

        INVENTORY_STUB.setFailReservations(false);
        Thread.sleep(1300);
        assertDoesNotThrow(this::reserve);
        assertTrue(INVENTORY_STUB.reserveCount() > requestsAfterOpen);
    }

    private void reserve() {
        inventoryClient.reserve(new InventoryReserveRequest(101L, "ORDER-SENTINEL-TEST", 1001L, 1));
    }

    private boolean hasBlockException(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            if (current instanceof BlockException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static void publishDegradeRule() {
        if (!RULE_PUBLISHED.compareAndSet(false, true)) {
            return;
        }
        String content = """
                [{"resource":"inventory-service","grade":1,"count":0.5,"timeWindow":1,
                "minRequestAmount":3,"statIntervalMs":10000,"slowRatioThreshold":0.5}]
                """;
        String body = formValue("dataId", "order-service-sentinel-degrade.json")
                + "&" + formValue("group", "SENTINEL_GROUP")
                + "&" + formValue("type", "json")
                + "&" + formValue("content", content);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://127.0.0.1:" + NACOS.getMappedPort(8848) + "/nacos/v1/cs/configs"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        try {
            HttpResponse<String> response = HttpClient.newHttpClient().send(
                    request, HttpResponse.BodyHandlers.ofString()
            );
            if (response.statusCode() != 200 || !response.body().contains("true")) {
                throw new IllegalStateException("Cannot publish Sentinel test rule: " + response.body());
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Cannot publish Sentinel test rule", exception);
        }
    }

    private static void bindNacosPorts(CreateContainerCmd command) {
        command.getHostConfig().withPortBindings(
                new PortBinding(Ports.Binding.bindPort(NACOS_PORT), new ExposedPort(8848)),
                new PortBinding(Ports.Binding.bindPort(NACOS_GRPC_PORT), new ExposedPort(9848))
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

    private static String formValue(String name, String value) {
        return URLEncoder.encode(name, StandardCharsets.UTF_8) + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
