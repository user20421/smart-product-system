package com.smart.ai.chat.intent;

public class AiIntentValidationException extends RuntimeException {

    public AiIntentValidationException(String message) {
        super(message);
    }

    public AiIntentValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
