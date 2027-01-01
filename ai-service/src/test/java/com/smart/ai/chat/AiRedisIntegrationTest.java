package com.smart.ai.chat;

import com.smart.ai.AiServiceApplication;
import com.smart.ai.chat.action.ActionStatus;
import com.smart.ai.chat.action.PendingActionService;
import com.smart.ai.chat.action.PendingCartAction;
import com.smart.ai.chat.service.ChatMemoryService;
import com.smart.common.test.IntegrationTest;
import com.smart.common.test.RedisTestResource;
import com.smart.common.test.TestResources;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@IntegrationTest
@SpringBootTest(classes = AiServiceApplication.class, properties = {
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.ai.openai.api-key=test-key",
        "ai.chat.history-ttl=2s",
        "ai.chat.context-ttl=2s"
})
class AiRedisIntegrationTest {

    private static RedisTestResource redis;

    @Autowired
    private ChatMemoryService chatMemoryService;
    @Autowired
    private PendingActionService pendingActionService;
    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeAll
    static void setUpResources() {
        redis = TestResources.redis();
    }

    @DynamicPropertySource
    static void redisProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.data.redis.host", () -> redis.host());
        registry.add("spring.data.redis.port", () -> redis.port());
        registry.add("spring.data.redis.password", () -> redis.password());
        registry.add("spring.data.redis.database", () -> redis.database());
        registry.add("ai.chat.key-prefix", () -> redis.keyPrefix());
    }

    @AfterEach
    void clearRedis() {
        redis.clear();
    }

    @Test
    void shouldStoreAndExpireConversationHistory() {
        chatMemoryService.append(
                1001L, "conversation-1", new UserMessage("问题"), new AssistantMessage("回答")
        );

        assertEquals(2, chatMemoryService.history(1001L, "conversation-1").size());
        assertTrue(redisTemplate.getExpire(redis.key("history:1001:conversation-1")) > 0);
        await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertTrue(chatMemoryService.history(1001L, "conversation-1").isEmpty())
        );
    }

    @Test
    void shouldStartPendingActionOnlyOnce() {
        PendingCartAction action = new PendingCartAction(
                "action-redis", 1001L, "conversation-1", 10000L, 20000L,
                "测试商品", "测试商品 标准版", 1,
                new BigDecimal("99.00"), new BigDecimal("99.00"), Instant.now(),
                Instant.now().plus(5, ChronoUnit.MINUTES)
        );
        pendingActionService.put(action);

        assertEquals("action-redis", pendingActionService.current(1001L, "conversation-1").actionId);
        assertTrue(pendingActionService.start(1001L, "conversation-1", "action-redis").isPresent());
        assertFalse(pendingActionService.start(1001L, "conversation-1", "action-redis").isPresent());
        PendingCartAction finished = pendingActionService.finish(
                pendingActionService.get(1001L, "conversation-1", "action-redis"),
                ActionStatus.SUCCEEDED,
                "加购成功",
                true
        );

        assertEquals(ActionStatus.SUCCEEDED, finished.status);
        assertEquals("加购成功", finished.resultMessage);
        assertTrue(redisTemplate.getExpire(redis.key("action:action-redis")) > 0);
    }
}
