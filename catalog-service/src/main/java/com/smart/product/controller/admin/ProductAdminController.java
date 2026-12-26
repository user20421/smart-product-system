package com.smart.product.controller.admin;

import com.smart.common.api.ApiResponse;
import com.smart.common.api.PageResponse;
import com.smart.product.controller.admin.request.ProductCreateRequest;
import com.smart.product.controller.admin.request.ProductStatusRequest;
import com.smart.product.controller.admin.request.ProductUpdateRequest;
import com.smart.product.controller.admin.response.ProductResponse;
import com.smart.product.domain.enums.ProductStatus;
import com.smart.product.service.ProductService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/admin/products")
public class ProductAdminController {

    private final ProductService productService;

    public ProductAdminController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<ProductResponse>> create(
            @Valid @RequestBody ProductCreateRequest request
    ) {
        ProductResponse response = productService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PostMapping("/reindex")
    public ApiResponse<Integer> reindexAll() {
        return ApiResponse.success(productService.reindexAll());
    }

    @PostMapping("/{id}/on-shelf")
    public ApiResponse<ProductResponse> onShelf(
            @PathVariable @Positive(message = "商品ID必须大于0") Long id,
            @Valid @RequestBody ProductStatusRequest request
    ) {
        return ApiResponse.success(productService.onShelf(id, request.version()));
    }

    @PostMapping("/{id}/off-shelf")
    public ApiResponse<ProductResponse> offShelf(
            @PathVariable @Positive(message = "商品ID必须大于0") Long id,
            @Valid @RequestBody ProductStatusRequest request
    ) {
        return ApiResponse.success(productService.offShelf(id, request.version()));
    }

    @PutMapping("/{id}")
    public ApiResponse<ProductResponse> update(
            @PathVariable @Positive(message = "商品ID必须大于0") Long id,
            @Valid @RequestBody ProductUpdateRequest request
    ) {
        return ApiResponse.success(productService.update(id, request));
    }

    @GetMapping("/{id}")
    public ApiResponse<ProductResponse> getById(
            @PathVariable @Positive(message = "商品ID必须大于0") Long id
    ) {
        return ApiResponse.success(productService.getById(id));
    }

    @GetMapping
    public ApiResponse<PageResponse<ProductResponse>> getPage(
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码必须大于或等于1") long pageNum,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,

            @RequestParam(required = false)
            @Size(max = 128, message = "搜索关键字不能超过128个字符") String keyword,

            @RequestParam(required = false)
            @Positive(message = "分类ID必须大于0") Long categoryId,

            @RequestParam(required = false)
            @Positive(message = "品牌ID必须大于0") Long brandId,

            @RequestParam(required = false) ProductStatus status
    ) {
        return ApiResponse.success(productService.getPage(
                pageNum, pageSize, keyword, categoryId, brandId, status
        ));
    }
}
