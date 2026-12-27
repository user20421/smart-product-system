package com.smart.ai.chat.intent;

import java.util.Map;

public record IntentResponse(
        Integer count,
        IntentName intent,
        Map<String, Object> params,
        String answer
) {
    public static IntentResponse of(int count, IntentName intent, Map<String, Object> params) {
        return new IntentResponse(count, intent, params, null);
    }
}
