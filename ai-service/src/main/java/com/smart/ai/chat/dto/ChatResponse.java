package com.smart.ai.chat.dto;

import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.product.api.dto.ProductSearchDTO;

import java.util.List;

public record ChatResponse(
        String conversationId,
        ChatIntent intent,
        String answer,
        List<ProductSearchDTO> products,
        List<OrderSummaryDTO> orders,
        boolean truncated,
        String viewAllUrl,
        CartActionDTO action
) {
}
