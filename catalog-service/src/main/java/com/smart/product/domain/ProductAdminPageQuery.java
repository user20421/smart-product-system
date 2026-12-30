package com.smart.product.domain;

import com.smart.product.domain.enums.ProductStatus;

public record ProductAdminPageQuery(
        String keyword,
        Long categoryId,
        Long brandId,
        ProductStatus status,
        long offset,
        long limit
) {
}
