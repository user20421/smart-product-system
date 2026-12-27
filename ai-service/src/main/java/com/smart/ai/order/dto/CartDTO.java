package com.smart.ai.order.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartDTO(List<CartItemDTO> items, Integer totalQuantity, BigDecimal totalAmount) {
}
