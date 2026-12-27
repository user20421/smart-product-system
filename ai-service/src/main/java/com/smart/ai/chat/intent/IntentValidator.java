package com.smart.ai.chat.intent;

import org.springframework.util.StringUtils;

import java.util.EnumSet;
import java.util.Set;

public final class IntentValidator {

    private static final Set<IntentName> NO_BUSINESS_INTENTS = EnumSet.of(
            IntentName.CHAT, IntentName.UNKNOWN, IntentName.NO_ACTION
    );
    private static final Set<IntentName> SPECIAL_INTENTS = EnumSet.of(
            IntentName.CHAT, IntentName.UNKNOWN, IntentName.NO_ACTION, IntentName.MULTIPLE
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
            case 0 -> NO_BUSINESS_INTENTS.contains(response.intent())
                    && response.params().isEmpty()
                    && (response.intent() == IntentName.CHAT)
                    == StringUtils.hasText(response.answer());
            case 1 -> !SPECIAL_INTENTS.contains(response.intent()) && !StringUtils.hasText(response.answer());
            case 2 -> response.intent() == IntentName.MULTIPLE
                    && response.params().isEmpty()
                    && !StringUtils.hasText(response.answer());
            default -> false;
        };
    }
}
