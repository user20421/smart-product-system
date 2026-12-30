package com.smart.promotion;

import com.alibaba.csp.sentinel.slots.block.flow.FlowRuleManager;
import com.smart.catalog.CatalogServiceApplication;
import com.smart.common.test.MySqlTestSupport;
import com.smart.common.test.NacosTestResource;
import com.smart.common.test.TestResources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@SpringBootTest(classes = CatalogServiceApplication.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@TestPropertySource(properties = {
        "spring.cloud.sentinel.enabled=true",
        "spring.cloud.sentinel.transport.dashboard=127.0.0.1:1",
        "search.backend=mysql",
        "search.replica.enabled=false"
})
class CatalogSentinelIntegrationTest extends MySqlTestSupport {

    private static NacosTestResource nacos;

    @MockitoBean
    private StringRedisTemplate redisTemplate;

    @Autowired
    private MockMvc mockMvc;

    @DynamicPropertySource
    static void sentinelProperties(DynamicPropertyRegistry registry) {
        nacos = TestResources.nacos();
        nacos.publish("catalog-service-sentinel-flow.json", """
                [{
                  "resource": "catalog:mysql:promotion",
                  "grade": 1,
                  "count": 1,
                  "intervalSec": 1,
                  "controlBehavior": 0,
                  "burst": 0,
                  "maxQueueingTimeoutMs": 0
                }]
                """);
        registry.add("spring.cloud.sentinel.transport.port", TestResources::availablePort);
        registry.add("spring.cloud.nacos.config.server-addr", nacos::serverAddr);
        registry.add("spring.cloud.sentinel.datasource.flow.nacos.server-addr", nacos::serverAddr);
        registry.add("spring.cloud.sentinel.datasource.flow.nacos.namespace", nacos::namespace);
        registry.add("spring.cloud.sentinel.datasource.flow.nacos.group-id", nacos::group);
    }

    @BeforeEach
    void simulateRedisOutage() {
        when(redisTemplate.opsForValue()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));
    }

    @AfterEach
    void clearRule() {
        nacos.publish("catalog-service-sentinel-flow.json", "[]");
        FlowRuleManager.loadRules(java.util.List.of());
    }

    @Test
    void shouldRateLimitMysqlFallbackAndRecover() throws Exception {
        mockMvc.perform(get("/api/open/promotions/current"))
                .andExpect(status().isOk());
        await().untilAsserted(() -> mockMvc.perform(get("/api/open/promotions/current"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("CATALOG_READ_BUSY")));

        nacos.publish("catalog-service-sentinel-flow.json", "[]");
        await().untilAsserted(() -> mockMvc.perform(get("/api/open/promotions/current"))
                .andExpect(status().isOk()));
    }
}
