package com.smart.ai.chat.dto;

import com.smart.ai.chat.action.ActionStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record CartActionDTO(
        String actionId,
        String conversationId,
        ActionStatus status,
        String message,
        Boolean added,
        Long productId,
        Long skuId,
        String productName,
        String skuName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal totalPrice,
        Instant expiresAt
) {
}
