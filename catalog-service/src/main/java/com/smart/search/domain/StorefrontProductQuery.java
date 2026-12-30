package com.smart.search.domain;

import java.math.BigDecimal;

public record StorefrontProductQuery(
        String keyword,
        Long categoryId,
        Long brandId,
        BigDecimal minPrice,
        BigDecimal maxPrice,
        String specName,
        String specValue,
        long offset,
        long limit,
        String cursorUpdatedAt,
        Long cursorId
) {
}
