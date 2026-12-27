package com.smart.ai.chat.action;

import com.smart.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class PendingActionService {

    private static final int MAX_ACTIONS = 100;

    private final Map<String, PendingCartAction> actions = Collections.synchronizedMap(
            new LinkedHashMap<String, PendingCartAction>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, PendingCartAction> eldest) {
                    return size() > MAX_ACTIONS;
                }
            }
    );

    public void put(PendingCartAction action) {
        synchronized (actions) {
            actions.values().stream()
                    .filter(existing -> existing.memberId.equals(action.memberId)
                            && existing.conversationId.equals(action.conversationId)
                            && existing.status == ActionStatus.PENDING)
                    .forEach(existing -> {
                        existing.status = ActionStatus.CANCELLED;
                        existing.resultMessage = "已由新的操作预览替代。";
                    });
            actions.put(action.actionId, action);
        }
    }

    public PendingCartAction get(Long memberId, String conversationId, String actionId) {
        PendingCartAction action = actions.get(actionId);
        if (action == null || !action.memberId.equals(memberId) || !action.conversationId.equals(conversationId)) {
            throw new BusinessException("ACTION_NOT_FOUND", "操作不存在或已失效", HttpStatus.NOT_FOUND);
        }
        if (action.status == ActionStatus.PENDING && Instant.now().isAfter(action.expiresAt)) {
            synchronized (action) {
                if (action.status == ActionStatus.PENDING) {
                    action.status = ActionStatus.EXPIRED;
                    action.resultMessage = "操作预览已过期，请重新生成。";
                }
            }
        }
        return action;
    }

    public void cancelForConversation(Long memberId, String conversationId) {
        synchronized (actions) {
            actions.values().stream()
                    .filter(action -> action.memberId.equals(memberId)
                            && action.conversationId.equals(conversationId)
                            && action.status == ActionStatus.PENDING)
                    .forEach(action -> {
                        action.status = ActionStatus.CANCELLED;
                        action.resultMessage = "退出登录，操作已取消。";
                    });
        }
    }
}
