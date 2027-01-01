package com.smart.ai.chat.action;

import com.smart.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
public class PendingActionService {

    private static final Duration EXECUTING_TTL = Duration.ofMinutes(5);
    private static final Duration TERMINAL_TTL = Duration.ofHours(1);

    private final PendingActionStore store;

    public PendingActionService(PendingActionStore store) {
        this.store = store;
    }

    public void put(PendingCartAction action) {
        store.put(action);
    }

    public PendingCartAction current(Long memberId, String conversationId) {
        PendingCartAction action = store.findCurrent(memberId, conversationId);
        return action == null ? null : get(memberId, conversationId, action.actionId);
    }

    public PendingCartAction get(Long memberId, String conversationId, String actionId) {
        PendingCartAction action = store.find(actionId);
        if (action == null || !action.memberId.equals(memberId) || !action.conversationId.equals(conversationId)) {
            throw new BusinessException("ACTION_NOT_FOUND", "操作不存在或已失效", HttpStatus.NOT_FOUND);
        }
        if (action.status == ActionStatus.PENDING && Instant.now().isAfter(action.expiresAt)) {
            store.transition(
                    memberId, conversationId, actionId, ActionStatus.PENDING, ActionStatus.EXPIRED,
                    "操作预览已过期，请重新生成。", null, TERMINAL_TTL
            );
            return get(memberId, conversationId, actionId);
        }
        return action;
    }

    public Optional<PendingCartAction> start(Long memberId, String conversationId, String actionId) {
        PendingCartAction action = get(memberId, conversationId, actionId);
        if (action.status != ActionStatus.PENDING) {
            return Optional.empty();
        }
        boolean started = store.transition(
                memberId, conversationId, actionId, ActionStatus.PENDING, ActionStatus.EXECUTING,
                "正在执行加购，请稍候。", null, EXECUTING_TTL
        );
        return started ? Optional.of(get(memberId, conversationId, actionId)) : Optional.empty();
    }

    public PendingCartAction finish(
            PendingCartAction action,
            ActionStatus status,
            String message,
            Boolean added
    ) {
        if (action.status != ActionStatus.EXECUTING && action.status != ActionStatus.UNKNOWN) {
            throw new IllegalStateException("只有执行中或结果未知的操作可以更新结果");
        }
        store.transition(
                action.memberId, action.conversationId, action.actionId, action.status,
                status, message, added, TERMINAL_TTL
        );
        return get(action.memberId, action.conversationId, action.actionId);
    }

    public Optional<PendingCartAction> cancel(Long memberId, String conversationId, String actionId) {
        PendingCartAction action = get(memberId, conversationId, actionId);
        if (action.status != ActionStatus.PENDING) {
            return Optional.empty();
        }
        boolean cancelled = store.transition(
                memberId, conversationId, actionId, ActionStatus.PENDING, ActionStatus.CANCELLED,
                "操作已取消，未执行任何修改。", null, TERMINAL_TTL
        );
        return cancelled ? Optional.of(get(memberId, conversationId, actionId)) : Optional.empty();
    }

    public void cancelForConversation(Long memberId, String conversationId) {
        store.cancelForConversation(memberId, conversationId);
    }
}
