package com.smart.product.api;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.product.api.dto.ProductSearchDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;

@FeignClient(name = "catalog-service", contextId = "storefrontProductClient", path = "/api/open/products", configuration = CatalogApiConfiguration.class)
public interface StorefrontProductClient {

    @GetMapping("/search")
    ApiResponse<PageResponse<ProductSearchDTO>> search(
            @RequestParam long pageNum,
            @RequestParam long pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Long brandId,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) String specName,
            @RequestParam(required = false) String specValue
    );

    @GetMapping("/{id}")
    ApiResponse<ProductSearchDTO> getById(@PathVariable Long id);
}
