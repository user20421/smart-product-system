package com.smart.ai.chat.action;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class RedisPendingActionStore implements PendingActionStore {

    private static final Duration TERMINAL_TTL = Duration.ofHours(1);
    private static final DefaultRedisScript<Long> PUT_SCRIPT = new DefaultRedisScript<>("""
            local old = redis.call('GET', KEYS[2])
            if old and old ~= ARGV[1] then
                local oldKey = ARGV[3] .. old
                if redis.call('HGET', oldKey, 'status') == 'PENDING' then
                    redis.call('HSET', oldKey, 'status', 'CANCELLED', 'resultMessage', ARGV[4])
                    redis.call('PEXPIRE', oldKey, 3600000)
                end
            end
            redis.call('SET', KEYS[2], ARGV[1], 'PX', ARGV[2])
            return 1
            """, Long.class);
    private static final DefaultRedisScript<Long> TRANSITION_SCRIPT = new DefaultRedisScript<>("""
            if redis.call('HGET', KEYS[1], 'memberId') ~= ARGV[1]
                or redis.call('HGET', KEYS[1], 'conversationId') ~= ARGV[2]
                or redis.call('HGET', KEYS[1], 'status') ~= ARGV[3] then
                return 0
            end
            redis.call('HSET', KEYS[1], 'status', ARGV[4], 'resultMessage', ARGV[5], 'added', ARGV[6])
            if tonumber(ARGV[7]) > 0 then
                redis.call('PEXPIRE', KEYS[1], ARGV[7])
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;
    private final String keyPrefix;

    public RedisPendingActionStore(
            StringRedisTemplate redisTemplate,
            @Value("${ai.chat.key-prefix:ai:}") String keyPrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public void put(PendingCartAction action) {
        Duration ttl = Duration.between(Instant.now(), action.expiresAt);
        if (ttl.isNegative() || ttl.isZero()) {
            action.status = ActionStatus.EXPIRED;
            action.resultMessage = "操作预览已过期，请重新生成。";
            ttl = TERMINAL_TTL;
        }
        redisTemplate.execute(
                PUT_SCRIPT,
                List.of(actionKey(action.actionId), indexKey(action.memberId, action.conversationId)),
                action.actionId,
                String.valueOf(ttl.toMillis()),
                keyPrefix + "action:",
                "已由新的操作预览替代。"
        );
        redisTemplate.opsForHash().putAll(actionKey(action.actionId), values(action));
        redisTemplate.expire(actionKey(action.actionId), ttl);
    }

    @Override
    public PendingCartAction find(String actionId) {
        Map<Object, Object> values = redisTemplate.opsForHash().entries(actionKey(actionId));
        return values.isEmpty() ? null : toAction(values);
    }

    @Override
    public PendingCartAction findCurrent(Long memberId, String conversationId) {
        String actionId = redisTemplate.opsForValue().get(indexKey(memberId, conversationId));
        return actionId == null ? null : find(actionId);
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
        Long result = redisTemplate.execute(
                TRANSITION_SCRIPT,
                List.of(actionKey(actionId)),
                String.valueOf(memberId),
                conversationId,
                expected.name(),
                target.name(),
                message,
                added == null ? "" : added.toString(),
                String.valueOf(ttl.toMillis())
        );
        return result != null && result == 1;
    }

    @Override
    public void cancelForConversation(Long memberId, String conversationId) {
        String actionId = redisTemplate.opsForValue().get(indexKey(memberId, conversationId));
        if (actionId != null) {
            transition(
                    memberId, conversationId, actionId, ActionStatus.PENDING, ActionStatus.CANCELLED,
                    "退出登录，操作已取消。", null, TERMINAL_TTL
            );
        }
    }

    private Map<String, String> values(PendingCartAction action) {
        Map<String, String> values = new HashMap<>();
        values.put("actionId", action.actionId);
        values.put("memberId", action.memberId.toString());
        values.put("conversationId", action.conversationId);
        values.put("productId", action.productId.toString());
        values.put("skuId", action.skuId.toString());
        values.put("productName", action.productName);
        values.put("skuName", action.skuName);
        values.put("quantity", String.valueOf(action.quantity));
        values.put("unitPrice", action.unitPrice.toPlainString());
        values.put("totalPrice", action.totalPrice.toPlainString());
        values.put("productUpdatedAt", action.productUpdatedAt == null ? "" : action.productUpdatedAt.toString());
        values.put("expiresAt", action.expiresAt.toString());
        values.put("status", action.status.name());
        values.put("resultMessage", action.resultMessage);
        values.put("added", action.added == null ? "" : action.added.toString());
        return values;
    }

    private PendingCartAction toAction(Map<Object, Object> values) {
        PendingCartAction action = new PendingCartAction(
                text(values, "actionId"),
                Long.valueOf(text(values, "memberId")),
                text(values, "conversationId"),
                Long.valueOf(text(values, "productId")),
                Long.valueOf(text(values, "skuId")),
                text(values, "productName"),
                text(values, "skuName"),
                Integer.parseInt(text(values, "quantity")),
                new BigDecimal(text(values, "unitPrice")),
                new BigDecimal(text(values, "totalPrice")),
                instant(values, "productUpdatedAt"),
                instant(values, "expiresAt")
        );
        action.status = ActionStatus.valueOf(text(values, "status"));
        action.resultMessage = text(values, "resultMessage");
        String added = text(values, "added");
        action.added = added.isEmpty() ? null : Boolean.valueOf(added);
        return action;
    }

    private Instant instant(Map<Object, Object> values, String field) {
        String value = text(values, field);
        return value.isEmpty() ? null : Instant.parse(value);
    }

    private String text(Map<Object, Object> values, String field) {
        Object value = values.get(field);
        return value == null ? "" : value.toString();
    }

    private String actionKey(String actionId) {
        return keyPrefix + "action:" + actionId;
    }

    private String indexKey(Long memberId, String conversationId) {
        return keyPrefix + "action:index:" + memberId + ":" + conversationId;
    }
}
