package com.smart.order.assistant;

import java.math.BigDecimal;

public record AfterSaleReviewItem(
        Long orderItemId,
        Long skuId,
        String skuName,
        Integer requestedQuantity,
        Integer orderedQuantity,
        Integer otherCommittedQuantity,
        Integer remainingQuantity,
        BigDecimal unitPrice,
        BigDecimal refundAmount
) {
}
