package com.smart.product.controller.admin;

import com.smart.product.common.api.ApiResponse;
import com.smart.product.common.api.PageResponse;
import com.smart.product.controller.admin.request.BrandCreateRequest;
import com.smart.product.controller.admin.request.BrandUpdateRequest;
import com.smart.product.controller.admin.response.BrandResponse;
import com.smart.product.domain.enums.BrandStatus;
import com.smart.product.service.BrandService;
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
@RequestMapping("/api/admin/brands")
public class BrandAdminController {

    private final BrandService brandService;

    public BrandAdminController(BrandService brandService) {
        this.brandService = brandService;
    }

    @PostMapping
    public ResponseEntity<ApiResponse<BrandResponse>> create(
            @Valid @RequestBody BrandCreateRequest request
    ) {
        BrandResponse response = brandService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @PutMapping("/{id}")
    public ApiResponse<BrandResponse> update(
            @PathVariable @Positive(message = "品牌ID必须大于0") Long id,
            @Valid @RequestBody BrandUpdateRequest request
    ) {
        return ApiResponse.success(brandService.update(id, request));
    }

    @GetMapping("/{id}")
    public ApiResponse<BrandResponse> getById(
            @PathVariable @Positive(message = "品牌ID必须大于0") Long id
    ) {
        return ApiResponse.success(brandService.getById(id));
    }

    @GetMapping
    public ApiResponse<PageResponse<BrandResponse>> getPage(
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "页码必须大于或等于1") long pageNum,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "每页条数必须大于或等于1")
            @Max(value = 100, message = "每页条数不能超过100") long pageSize,

            @RequestParam(required = false)
            @Size(max = 64, message = "搜索关键字不能超过64个字符") String keyword,

            @RequestParam(required = false) BrandStatus status
    ) {
        return ApiResponse.success(brandService.getPage(pageNum, pageSize, keyword, status));
    }
}
