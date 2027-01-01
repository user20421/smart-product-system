package com.smart.ai.chat.action;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class InMemoryPendingActionStore implements PendingActionStore {

    private final Map<String, PendingCartAction> actions = new HashMap<>();
    private final Map<String, String> currentActions = new HashMap<>();

    @Override
    public synchronized void put(PendingCartAction action) {
        actions.values().stream()
                .filter(existing -> existing.memberId.equals(action.memberId)
                        && existing.conversationId.equals(action.conversationId)
                        && existing.status == ActionStatus.PENDING)
                .forEach(existing -> {
                    existing.status = ActionStatus.CANCELLED;
                    existing.resultMessage = "已由新的操作预览替代。";
                });
        actions.put(action.actionId, action);
        currentActions.put(currentKey(action.memberId, action.conversationId), action.actionId);
    }

    @Override
    public PendingCartAction find(String actionId) {
        return actions.get(actionId);
    }

    @Override
    public synchronized PendingCartAction findCurrent(Long memberId, String conversationId) {
        String actionId = currentActions.get(currentKey(memberId, conversationId));
        return actionId == null ? null : actions.get(actionId);
    }

    @Override
    public boolean transition(
            Long memberId,
            String conversationId,
            String actionId,
            ActionStatus expected,
            ActionStatus target,
            String message,
            Boolean added,
            Duration ttl
    ) {
        PendingCartAction action = actions.get(actionId);
        if (action == null) {
            return false;
        }
        synchronized (action) {
            if (!action.memberId.equals(memberId)
                    || !action.conversationId.equals(conversationId)
                    || action.status != expected) {
                return false;
            }
            action.status = target;
            action.resultMessage = message;
            action.added = added;
            return true;
        }
    }

    @Override
    public synchronized void cancelForConversation(Long memberId, String conversationId) {
        actions.values().stream()
                .filter(action -> action.memberId.equals(memberId)
                        && action.conversationId.equals(conversationId)
                        && action.status == ActionStatus.PENDING)
                .forEach(action -> {
                    action.status = ActionStatus.CANCELLED;
                    action.resultMessage = "退出登录，操作已取消。";
                });
    }

    private String currentKey(Long memberId, String conversationId) {
        return memberId + ":" + conversationId;
    }
}
