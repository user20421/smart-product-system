package com.smart.search.service;

import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.search.controller.response.ProductSearchResponse;

import java.math.BigDecimal;

public interface ProductSearchService {

    PageResponse<ProductSearchResponse> search(
            long pageNum,
            long pageSize,
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    );

    CursorPageResponse<ProductSearchResponse> searchAfter(
            long pageSize,
            String cursor,
            String keyword,
            Long categoryId,
            Long brandId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String specName,
            String specValue
    );

    ProductSearchResponse getById(Long productId);
}
