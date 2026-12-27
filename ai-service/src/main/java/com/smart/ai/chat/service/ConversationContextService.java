package com.smart.ai.chat.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.product.api.dto.ProductSearchDTO;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class ConversationContextService {

    private static final int MAX_CONVERSATIONS = 100;
    private static final int MAX_REFERENCES = 5;
    private static final Set<String> SINGLE_PRODUCT_PRICE_QUESTIONS = Set.of("它多少钱", "这个多少钱", "这个商品多少钱");

    private final Map<String, ContextView> contexts = Collections.synchronizedMap(
            new LinkedHashMap<String, ContextView>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, ContextView> eldest) {
                    return size() > MAX_CONVERSATIONS;
                }
            }
    );
    private final ObjectMapper objectMapper;

    public ConversationContextService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public void remember(
            Long memberId,
            String conversationId,
            ChatIntent intent,
            List<ProductSearchDTO> products,
            List<OrderSummaryDTO> orders
    ) {
        synchronized (contexts) {
            ContextView current = contexts.getOrDefault(key(memberId, conversationId), ContextView.empty());
            ContextView updated = switch (intent) {
                case PRODUCT_SEARCH, PRODUCT_DETAIL -> new ContextView(
                        products.stream().limit(MAX_REFERENCES).map(product -> new EntityRef(product.id(), product.name())).toList(),
                        current.recentOrders()
                );
                case ORDER_SEARCH, ORDER_DETAIL -> new ContextView(
                        current.recentProducts(),
                        orders.stream().limit(MAX_REFERENCES).map(order -> new EntityRef(order.id(), order.orderNo())).toList()
                );
                default -> current;
            };
            contexts.put(key(memberId, conversationId), updated);
        }
    }

    public Optional<Long> uniqueProductIdFor(Long memberId, String conversationId, String text) {
        String normalized = text.replaceAll("[\\s？?。！!，,、]+", "");
        if (!SINGLE_PRODUCT_PRICE_QUESTIONS.contains(normalized)) {
            return Optional.empty();
        }
        synchronized (contexts) {
            ContextView context = contexts.getOrDefault(key(memberId, conversationId), ContextView.empty());
            if (context.recentProducts().size() == 1) {
                return Optional.of(context.recentProducts().get(0).id());
            }
            return Optional.empty();
        }
    }

    public String prompt(Long memberId, String conversationId) {
        ContextView context;
        synchronized (contexts) {
            context = contexts.getOrDefault(key(memberId, conversationId), ContextView.empty());
        }
        try {
            return objectMapper.writeValueAsString(context);
        } catch (JsonProcessingException exception) {
            return "{\"recentProducts\":[],\"recentOrders\":[]}";
        }
    }

    public void clear(Long memberId, String conversationId) {
        contexts.remove(key(memberId, conversationId));
    }

    private String key(Long memberId, String conversationId) {
        return memberId + ":" + conversationId;
    }

    public record EntityRef(Long id, String name) {
    }

    public record ContextView(List<EntityRef> recentProducts, List<EntityRef> recentOrders) {
        static ContextView empty() {
            return new ContextView(List.of(), List.of());
        }
    }
}
