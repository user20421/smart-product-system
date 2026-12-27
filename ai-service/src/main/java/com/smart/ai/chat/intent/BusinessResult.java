package com.smart.ai.chat.intent;

import com.smart.ai.chat.model.ChatIntent;
import com.smart.ai.order.dto.OrderSummaryDTO;
import com.smart.product.api.dto.ProductSearchDTO;

import java.util.List;

public record BusinessResult(
        ChatIntent intent,
        String answer,
        List<ProductSearchDTO> products,
        List<OrderSummaryDTO> orders,
        boolean truncated,
        String viewAllUrl
) {
    public static BusinessResult of(ChatIntent intent, String answer) {
        return new BusinessResult(intent, answer, List.of(), List.of(), false, null);
    }
}
