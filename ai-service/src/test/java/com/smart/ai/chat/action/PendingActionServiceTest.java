package com.smart.ai.chat.action;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PendingActionServiceTest {

    private final PendingActionService pendingActionService = new PendingActionService(new InMemoryPendingActionStore());

    @Test
    void shouldCancelPendingActionWhenLoggingOut() {
        PendingCartAction action = new PendingCartAction(
                "action-1", 1001L, "conversation-1", 10000L, 20000L,
                "华为 Mate 80", "华为 Mate 80 256GB / 白色", 1,
                new BigDecimal("4999.00"), new BigDecimal("4999.00"), Instant.now(),
                Instant.now().plus(5, ChronoUnit.MINUTES)
        );
        pendingActionService.put(action);

        pendingActionService.cancelForConversation(1001L, "conversation-1");
        var result = pendingActionService.get(1001L, "conversation-1", "action-1");

        assertEquals(ActionStatus.CANCELLED, result.status);
        assertEquals("退出登录，操作已取消。", result.resultMessage);
    }

    @Test
    void shouldReplacePendingActionWithNewPreview() {
        pendingActionService.put(action("action-1"));
        pendingActionService.put(action("action-2"));

        assertEquals(ActionStatus.CANCELLED, pendingActionService.get(1001L, "conversation-1", "action-1").status);
        assertEquals(ActionStatus.PENDING, pendingActionService.get(1001L, "conversation-1", "action-2").status);
    }

    @Test
    void shouldRestoreCurrentActionByConversation() {
        pendingActionService.put(action("action-1"));

        PendingCartAction current = pendingActionService.current(1001L, "conversation-1");

        assertEquals("action-1", current.actionId);
        assertEquals(ActionStatus.PENDING, current.status);
    }

    private PendingCartAction action(String actionId) {
        return new PendingCartAction(
                actionId, 1001L, "conversation-1", 10000L, 20000L,
                "华为 Mate 80", "华为 Mate 80 256GB / 白色", 1,
                new BigDecimal("4999.00"), new BigDecimal("4999.00"), Instant.now(),
                Instant.now().plus(5, ChronoUnit.MINUTES)
        );
    }
}
