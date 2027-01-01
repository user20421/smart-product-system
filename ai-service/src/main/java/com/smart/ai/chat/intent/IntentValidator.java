package com.smart.ai.chat.intent;

import org.springframework.util.StringUtils;

import java.util.EnumSet;
import java.util.Set;

public final class IntentValidator {

    private static final Set<IntentName> SPECIAL_INTENTS = EnumSet.of(
            IntentName.CHAT, IntentName.UNKNOWN, IntentName.NO_ACTION, IntentName.MULTIPLE, IntentName.GUIDE
    );

    private IntentValidator() {
    }

    public static boolean hasValidStructure(IntentResponse response) {
        if (response == null || response.count() == null || response.intent() == null || response.params() == null) {
            return false;
        }
        if (response.answer() != null && response.answer().length() > 4000) {
            return false;
        }
        return switch (response.count()) {
            case 0 -> validNoBusinessIntent(response);
            case 1 -> !SPECIAL_INTENTS.contains(response.intent()) && !StringUtils.hasText(response.answer());
            case 2 -> response.intent() == IntentName.MULTIPLE
                    && response.params().isEmpty()
                    && !StringUtils.hasText(response.answer());
            default -> false;
        };
    }

    private static boolean validNoBusinessIntent(IntentResponse response) {
        return switch (response.intent()) {
            case CHAT -> response.params().isEmpty() && StringUtils.hasText(response.answer());
            case UNKNOWN, NO_ACTION -> response.params().isEmpty() && !StringUtils.hasText(response.answer());
            case GUIDE -> response.params().size() == 1
                    && response.params().get("topic") instanceof String topic
                    && StringUtils.hasText(topic)
                    && !StringUtils.hasText(response.answer());
            default -> false;
        };
    }
}
