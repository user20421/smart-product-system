package com.smart.product.controller.admin;

import com.smart.product.common.api.ApiResponse;
import com.smart.product.controller.admin.request.CategoryCreateRequest;
import com.smart.product.controller.admin.request.CategoryUpdateRequest;
import com.smart.product.controller.admin.response.CategoryResponse;
import com.smart.product.service.CategoryService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
@RequestMapping("/api/admin/categories")
public class CategoryAdminController {

    private final CategoryService categoryService;

    public CategoryAdminController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<CategoryResponse>> create(
            @Valid @RequestBody CategoryCreateRequest request
    ) {
        CategoryResponse response = categoryService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    public ApiResponse<CategoryResponse> update(
            @PathVariable @Positive(message = "分类ID必须大于0") Long id,
            @Valid @RequestBody CategoryUpdateRequest request
    ) {
        return ApiResponse.success(categoryService.update(id, request));
    }

    @GetMapping("/{id}")
    public ApiResponse<CategoryResponse> getById(
            @PathVariable @Positive(message = "分类ID必须大于0") Long id
    ) {
        return ApiResponse.success(categoryService.getById(id));
    }

    @GetMapping("/tree")
    public ApiResponse<List<CategoryResponse>> getTree() {
        return ApiResponse.success(categoryService.getTree());
    }
}
