package com.smart.product.api.dto;

import java.time.LocalDateTime;
import java.util.List;

public record PromotionWindowDTO(
        LocalDateTime startAt,
        LocalDateTime endAt,
        List<PromotionProductDTO> products
) {
}
