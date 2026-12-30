package com.smart.ai.chat.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.product.api.dto.ProductSearchDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Service
public class ConversationContextService {

    private static final Logger log = LoggerFactory.getLogger(ConversationContextService.class);
    private static final int MAX_REFERENCES = 5;
    private static final Set<String> SINGLE_PRODUCT_PRICE_QUESTIONS = Set.of("它多少钱", "这个多少钱", "这个商品多少钱");

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final String keyPrefix;
    private final Duration contextTtl;

    public ConversationContextService(
            StringRedisTemplate redisTemplate,
            ObjectMapper objectMapper,
            @Value("${ai.chat.key-prefix:ai:}") String keyPrefix,
            @Value("${ai.chat.context-ttl:PT30M}") Duration contextTtl
    ) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.keyPrefix = keyPrefix;
        this.contextTtl = contextTtl;
    }

    public void remember(
            Long memberId,
            String conversationId,
            ChatIntent intent,
            List<ProductSearchDTO> products,
            List<OrderSummaryDTO> orders
    ) {
        ContextView current = read(memberId, conversationId);
        ContextView updated = switch (intent) {
            case PRODUCT_SEARCH, PRODUCT_DETAIL -> new ContextView(
                    products.stream().limit(MAX_REFERENCES).map(product -> new EntityRef(product.id(), product.name())).toList(),
                    current.recentOrders()
            );
            case ORDER_SEARCH -> new ContextView(
                    current.recentProducts(),
                    orders.stream().limit(MAX_REFERENCES).map(order -> new EntityRef(order.id(), order.orderNo())).toList()
            );
            default -> current;
        };
        write(memberId, conversationId, updated);
    }

    public Optional<Long> uniqueProductIdFor(Long memberId, String conversationId, String text) {
        String normalized = text.replaceAll("[\\s？?。！!，,、]+", "");
        if (!SINGLE_PRODUCT_PRICE_QUESTIONS.contains(normalized)) {
            return Optional.empty();
        }
        ContextView context = read(memberId, conversationId);
        if (context.recentProducts().size() == 1) {
            return Optional.of(context.recentProducts().getFirst().id());
        }
        return Optional.empty();
    }

    public String prompt(Long memberId, String conversationId) {
        try {
            return objectMapper.writeValueAsString(read(memberId, conversationId));
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            return "{\"recentProducts\":[],\"recentOrders\":[]}";
        }
    }

    public void clear(Long memberId, String conversationId) {
        try {
            redisTemplate.delete(key(memberId, conversationId));
        } catch (RuntimeException exception) {
            log.warn("AI conversation context cleanup failed: {}", exception.getClass().getSimpleName());
        }
    }

    private ContextView read(Long memberId, String conversationId) {
        try {
            String json = redisTemplate.opsForValue().get(key(memberId, conversationId));
            return json == null ? ContextView.empty() : objectMapper.readValue(json, ContextView.class);
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("AI conversation context is unavailable: {}", exception.getClass().getSimpleName());
            return ContextView.empty();
        }
    }

    private void write(Long memberId, String conversationId, ContextView context) {
        try {
            redisTemplate.opsForValue().set(
                    key(memberId, conversationId), objectMapper.writeValueAsString(context), contextTtl
            );
        } catch (RuntimeException | com.fasterxml.jackson.core.JsonProcessingException exception) {
            log.warn("AI conversation context update failed: {}", exception.getClass().getSimpleName());
        }
    }

    private String key(Long memberId, String conversationId) {
        return keyPrefix + "context:" + memberId + ":" + conversationId;
    }

    public record EntityRef(Long id, String name) {
    }

    public record ContextView(List<EntityRef> recentProducts, List<EntityRef> recentOrders) {
        static ContextView empty() {
            return new ContextView(List.of(), List.of());
        }
    }
}
