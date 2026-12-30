package com.smart.ai.chat.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class ChatMemoryService {

    private static final Logger log = LoggerFactory.getLogger(ChatMemoryService.class);
    private static final int MAX_MESSAGES = 10;

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final Duration historyTtl;

    public ChatMemoryService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${ai.chat.key-prefix:ai:}") String keyPrefix,
            @Value("${ai.chat.history-ttl:PT30M}") Duration historyTtl
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.keyPrefix = keyPrefix;
        this.historyTtl = historyTtl;
    }

    public List<Message> history(Long memberId, String conversationId) {
        try {
            String json = redisTemplate.opsForValue().get(key(memberId, conversationId));
            if (json == null) {
                return List.of();
            }
            return objectMapper.readValue(json, new TypeReference<List<StoredMessage>>() {
                    }).stream()
                    .map(this::toMessage)
                    .toList();
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("AI conversation history is unavailable: {}", exception.getClass().getSimpleName());
            return List.of();
        }
    }

    public List<Message> recentHistory(Long memberId, String conversationId, int maxMessages) {
        List<Message> history = history(memberId, conversationId);
        return history.subList(Math.max(0, history.size() - maxMessages), history.size());
    }

    public void clear(Long memberId, String conversationId) {
        try {
            redisTemplate.delete(key(memberId, conversationId));
        } catch (RuntimeException exception) {
            log.warn("AI conversation history cleanup failed: {}", exception.getClass().getSimpleName());
        }
    }

    public void append(Long memberId, String conversationId, Message userMessage, Message assistantMessage) {
        try {
            List<Message> updated = new ArrayList<>(history(memberId, conversationId));
            updated.add(userMessage);
            updated.add(assistantMessage);
            if (updated.size() > MAX_MESSAGES) {
                updated = new ArrayList<>(updated.subList(updated.size() - MAX_MESSAGES, updated.size()));
            }
            List<StoredMessage> stored = updated.stream().map(this::toStoredMessage).toList();
            redisTemplate.opsForValue().set(
                    key(memberId, conversationId), objectMapper.writeValueAsString(stored), historyTtl
            );
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("AI conversation history update failed: {}", exception.getClass().getSimpleName());
        }
    }

    private StoredMessage toStoredMessage(Message message) {
        return new StoredMessage(message.getMessageType(), message.getText());
    }

    private Message toMessage(StoredMessage message) {
        if (message.type() == MessageType.USER) {
            return new UserMessage(message.text());
        }
        if (message.type() == MessageType.ASSISTANT) {
            return new AssistantMessage(message.text());
        }
        if (message.type() == MessageType.SYSTEM) {
            return new SystemMessage(message.text());
        }
        throw new IllegalArgumentException("Unsupported AI history message type");
    }

    private String key(Long memberId, String conversationId) {
        return keyPrefix + "history:" + memberId + ":" + conversationId;
    }

    private record StoredMessage(MessageType type, String text) {
    }
}
