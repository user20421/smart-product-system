package com.smart.order.controller.response;

import java.math.BigDecimal;

public record AfterSaleItemResponse(
        Long orderItemId,
        Long skuId,
        String skuName,
        Integer quantity,
        BigDecimal unitPrice,
        BigDecimal refundAmount
) {
}
