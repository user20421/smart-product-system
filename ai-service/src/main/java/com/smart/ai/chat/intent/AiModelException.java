package com.smart.ai.chat.intent;

import org.springframework.web.client.HttpStatusCodeException;

public class AiModelException extends RuntimeException {

    public enum Kind {
        QUOTA_EXHAUSTED,
        RATE_LIMITED,
        UNAVAILABLE
    }

    private final Kind kind;

    private AiModelException(Kind kind, RuntimeException cause) {
        super(cause.getMessage(), cause);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    public static AiModelException from(RuntimeException cause) {
        return new AiModelException(detectKind(cause), cause);
    }

    private static Kind detectKind(RuntimeException exception) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            String message = current.getMessage();
            if (isQuotaError(message)) {
                return Kind.QUOTA_EXHAUSTED;
            }
            if (current instanceof HttpStatusCodeException statusException) {
                String body = statusException.getResponseBodyAsString();
                if (isQuotaError(body)) {
                    return Kind.QUOTA_EXHAUSTED;
                }
                if (statusException.getStatusCode().value() == 429) {
                    return Kind.RATE_LIMITED;
                }
            }
            if (isRateLimit(message)) {
                return Kind.RATE_LIMITED;
            }
        }
        return Kind.UNAVAILABLE;
    }

    private static boolean isQuotaError(String text) {
        if (text == null) {
            return false;
        }
        String normalized = text.toLowerCase();
        return normalized.contains("allocationquota")
                || normalized.contains("freetieronly")
                || normalized.contains("insufficient_quota")
                || normalized.contains("quota_exceeded")
                || normalized.contains("quota exceeded")
                || normalized.contains("token quota")
                || normalized.contains("额度不足")
                || normalized.contains("额度已用完")
                || normalized.contains("配额不足")
                || normalized.contains("配额已用完");
    }

    private static boolean isRateLimit(String text) {
        if (text == null) {
            return false;
        }
        String normalized = text.toLowerCase();
        return normalized.contains("too many requests")
                || normalized.contains("rate limit")
                || normalized.contains("throttling")
                || normalized.contains("请求过多")
                || normalized.contains("请求频繁")
                || normalized.contains("限流");
    }
}
