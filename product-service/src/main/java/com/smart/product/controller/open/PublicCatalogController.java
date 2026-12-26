package com.smart.product.controller.open;

import com.smart.common.api.ApiResponse;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.product.controller.admin.response.CategoryResponse;
import com.smart.product.service.BrandService;
import com.smart.product.service.CategoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/open")
public class PublicCatalogController {

    private final CategoryService categoryService;
    private final BrandService brandService;

    public PublicCatalogController(CategoryService categoryService, BrandService brandService) {
        this.categoryService = categoryService;
        this.brandService = brandService;
    }

    @GetMapping("/categories/tree")
    public ApiResponse<List<CategoryResponse>> getEnabledCategoryTree() {
        return ApiResponse.success(categoryService.getEnabledTree());
    }

    @GetMapping("/brands")
    public ApiResponse<List<BrandResponse>> getEnabledBrands() {
        return ApiResponse.success(brandService.getEnabledBrands());
    }
}
