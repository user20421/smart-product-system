package com.smart.order;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.smart.common.test.MySqlTestSupport;
import com.smart.common.test.NacosTestResource;
import com.smart.common.test.TestResources;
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

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = OrderServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.cloud.sentinel.enabled=true",
        "spring.cloud.circuitbreaker.sentinel.enabled=true",
        "spring.cloud.sentinel.transport.dashboard=127.0.0.1:1",
        "order.expiration.enabled=false",
        "order.payment-recovery.enabled=false",
        "security.internal.token=integration-internal-token"
})
class SentinelCircuitBreakerIntegrationTest extends MySqlTestSupport {

    private static final InventoryStubServer INVENTORY_STUB = new InventoryStubServer();

    @Autowired
    private InventoryClient inventoryClient;

    @DynamicPropertySource
    static void sentinelProperties(DynamicPropertyRegistry registry) {
        NacosTestResource nacos = TestResources.nacos();
        publishDegradeRule(nacos);
        registry.add("spring.rabbitmq.host", () -> TestResources.rabbitMq().host());
        registry.add("spring.rabbitmq.port", () -> TestResources.rabbitMq().port());
        registry.add("spring.rabbitmq.username", () -> TestResources.rabbitMq().username());
        registry.add("spring.rabbitmq.password", () -> TestResources.rabbitMq().password());
        registry.add("spring.rabbitmq.virtual-host", () -> TestResources.rabbitMq().virtualHost());
        registry.add("spring.data.redis.host", () -> TestResources.redis().host());
        registry.add("spring.data.redis.port", () -> TestResources.redis().port());
        registry.add("spring.data.redis.password", () -> TestResources.redis().password());
        registry.add("spring.data.redis.database", () -> TestResources.redis().database());
        registry.add("spring.cloud.openfeign.client.config.inventory-service.url", INVENTORY_STUB::getUrl);
        registry.add("spring.cloud.sentinel.transport.port", TestResources::availablePort);
        registry.add("spring.cloud.nacos.config.server-addr", nacos::serverAddr);
        registry.add("spring.cloud.sentinel.datasource.degrade.nacos.server-addr", nacos::serverAddr);
        registry.add("spring.cloud.sentinel.datasource.degrade.nacos.namespace", nacos::namespace);
        registry.add("spring.cloud.sentinel.datasource.degrade.nacos.group-id", nacos::group);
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

    private static void publishDegradeRule(NacosTestResource nacos) {
        String content = """
                [{"resource":"inventory-service","grade":1,"count":0.5,"timeWindow":1,
                "minRequestAmount":3,"statIntervalMs":10000,"slowRatioThreshold":0.5}]
                """;
        nacos.publish("order-service-sentinel-degrade.json", content);
    }
}
