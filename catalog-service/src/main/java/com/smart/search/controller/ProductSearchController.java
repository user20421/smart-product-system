package com.smart.search.controller;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.CursorPageResponse;
import com.smart.common.api.PageResponse;
import com.smart.search.controller.response.ProductSearchResponse;
import com.smart.search.service.ProductSearchService;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@Validated
@RestController
@RequestMapping("/api/open/products")
public class ProductSearchController {

    private final ProductSearchService productSearchService;

    public ProductSearchController(ProductSearchService productSearchService) {
        this.productSearchService = productSearchService;
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductSearchResponse> getById(
            @PathVariable @Positive(message = "商品ID必须大于0") Long id
    ) {
        return ApiResponse.success(productSearchService.getById(id));
    }

    @GetMapping("/search/cursor")
    public ApiResponse<CursorPageResponse<ProductSearchResponse>> searchAfter(
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,
            @RequestParam(required = false) @Size(max = 512, message = "分页游标过长") String cursor,
            @RequestParam(required = false) @Size(max = 128, message = "搜索关键字不能超过128个字符") String keyword,
            @RequestParam(required = false) @Positive(message = "分类ID必须大于0") Long categoryId,
            @RequestParam(required = false) @Positive(message = "品牌ID必须大于0") Long brandId,
            @RequestParam(required = false) @DecimalMin(value = "0.00", message = "最低价格不能小于0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin(value = "0.00", message = "最高价格不能小于0") BigDecimal maxPrice,
            @RequestParam(required = false) @Size(max = 32, message = "规格名称不能超过32个字符") String specName,
            @RequestParam(required = false) @Size(max = 64, message = "规格值不能超过64个字符") String specValue
    ) {
        return ApiResponse.success(productSearchService.searchAfter(
                pageSize, cursor, keyword, categoryId, brandId, minPrice, maxPrice, specName, specValue
        ));
    }

    @GetMapping("/search")
    public ApiResponse<PageResponse<ProductSearchResponse>> search(
            @RequestParam(defaultValue = "1") @Min(value = 1, message = "页码必须大于或等于1") long pageNum,
            @RequestParam(defaultValue = "10") @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,
            @RequestParam(required = false) @Size(max = 128, message = "搜索关键字不能超过128个字符") String keyword,
            @RequestParam(required = false) @Positive(message = "分类ID必须大于0") Long categoryId,
            @RequestParam(required = false) @Positive(message = "品牌ID必须大于0") Long brandId,
            @RequestParam(required = false) @DecimalMin(value = "0.00", message = "最低价格不能小于0") BigDecimal minPrice,
            @RequestParam(required = false) @DecimalMin(value = "0.00", message = "最高价格不能小于0") BigDecimal maxPrice,
            @RequestParam(required = false) @Size(max = 32, message = "规格名称不能超过32个字符") String specName,
            @RequestParam(required = false) @Size(max = 64, message = "规格值不能超过64个字符") String specValue
    ) {
        return ApiResponse.success(productSearchService.search(
                pageNum, pageSize, keyword, categoryId, brandId, minPrice, maxPrice, specName, specValue
        ));
    }
}
