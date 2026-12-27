package com.smart.ai.chat.service;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ChatMemoryService {

    private static final int MAX_CONVERSATIONS = 100;
    private static final int MAX_MESSAGES = 10;

    private final Map<String, List<Message>> histories = Collections.synchronizedMap(
            new LinkedHashMap<String, List<Message>>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<Message>> eldest) {
                    return size() > MAX_CONVERSATIONS;
                }
            }
    );

    public List<Message> history(Long memberId, String conversationId) {
        synchronized (histories) {
            return List.copyOf(histories.getOrDefault(key(memberId, conversationId), List.of()));
        }
    }

    public List<Message> recentHistory(Long memberId, String conversationId, int maxMessages) {
        List<Message> history = history(memberId, conversationId);
        return history.subList(Math.max(0, history.size() - maxMessages), history.size());
    }

    public void clear(Long memberId, String conversationId) {
        histories.remove(key(memberId, conversationId));
    }

    public void append(Long memberId, String conversationId, Message userMessage, Message assistantMessage) {
        String key = key(memberId, conversationId);
        synchronized (histories) {
            List<Message> updated = new ArrayList<>(histories.getOrDefault(key, List.of()));
            updated.add(userMessage);
            updated.add(assistantMessage);
            if (updated.size() > MAX_MESSAGES) {
                updated = new ArrayList<>(updated.subList(updated.size() - MAX_MESSAGES, updated.size()));
            }
            histories.put(key, updated);
        }
    }

    private String key(Long memberId, String conversationId) {
        return memberId + ":" + conversationId;
    }
}
