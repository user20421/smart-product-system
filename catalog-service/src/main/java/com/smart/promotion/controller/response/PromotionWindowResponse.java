package com.smart.promotion.controller.response;

import java.time.LocalDateTime;
import java.util.List;

public record PromotionWindowResponse(
        LocalDateTime startAt,
        LocalDateTime endAt,
        List<PromotionProductResponse> products
) {
}
