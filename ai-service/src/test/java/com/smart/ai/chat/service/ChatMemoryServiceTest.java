package com.smart.ai.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChatMemoryServiceTest {

    private final ChatMemoryService memoryService = new ChatMemoryService(
            TestRedisFactory.create(), new ObjectMapper(), "test:", java.time.Duration.ofMinutes(30)
    );

    @Test
    void shouldKeepRecentCompleteTurnsAndClearByMember() {
        for (int index = 0; index < 6; index++) {
            memoryService.append(1001L, "conversation-1", new UserMessage("问题" + index), new AssistantMessage("回答" + index));
        }
        memoryService.append(1002L, "conversation-1", new UserMessage("其他会员"), new AssistantMessage("独立会话"));

        assertEquals(10, memoryService.history(1001L, "conversation-1").size());
        assertEquals(4, memoryService.recentHistory(1001L, "conversation-1", 4).size());
        assertEquals("问题1", memoryService.history(1001L, "conversation-1").get(0).getText());

        memoryService.clear(1001L, "conversation-1");

        assertTrue(memoryService.history(1001L, "conversation-1").isEmpty());
        assertEquals(2, memoryService.history(1002L, "conversation-1").size());
    }
}
