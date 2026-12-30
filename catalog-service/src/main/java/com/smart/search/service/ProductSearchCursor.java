package com.smart.search.service;

import com.smart.common.api.SortCursor;

import java.math.BigDecimal;

final class ProductSearchCursor {

    private ProductSearchCursor() {
    }

    static String context(
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    ) {
        return SortCursor.context(
                String.valueOf(keyword), String.valueOf(categoryId), String.valueOf(brandId),
                String.valueOf(minPrice), String.valueOf(maxPrice), String.valueOf(specName), String.valueOf(specValue)
        );
    }

    static SortCursor decode(String encoded, String context) {
        return SortCursor.decode(encoded, context);
    }
}
