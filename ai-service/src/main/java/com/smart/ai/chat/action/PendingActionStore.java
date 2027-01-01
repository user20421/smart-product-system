package com.smart.ai.chat.action;

import java.time.Duration;

public interface PendingActionStore {

    void put(PendingCartAction action);

    PendingCartAction find(String actionId);

    PendingCartAction findCurrent(Long memberId, String conversationId);

    boolean transition(
            Long memberId,
            String conversationId,
            String actionId,
            ActionStatus expected,
            ActionStatus target,
            String message,
            Boolean added,
            Duration ttl
    );

    void cancelForConversation(Long memberId, String conversationId);
}
