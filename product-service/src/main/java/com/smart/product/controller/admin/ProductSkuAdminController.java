package com.smart.product.controller.admin;

import com.smart.product.common.api.ApiResponse;
import com.smart.product.controller.admin.request.SkuCreateRequest;
import com.smart.product.controller.admin.request.SkuUpdateRequest;
import com.smart.product.controller.admin.response.SkuResponse;
import com.smart.product.service.ProductSkuService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Validated
@RestController
public class ProductSkuAdminController {

    private final ProductSkuService productSkuService;

    public ProductSkuAdminController(ProductSkuService productSkuService) {
        this.productSkuService = productSkuService;
    }

    @PostMapping("/api/admin/products/{spuId}/skus")
    public ResponseEntity<ApiResponse<SkuResponse>> create(
            @PathVariable @Positive(message = "商品ID必须大于0") Long spuId,
            @Valid @RequestBody SkuCreateRequest request
    ) {
        SkuResponse response = productSkuService.create(spuId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(response));
    }

    @GetMapping("/api/admin/products/{spuId}/skus")
    public ApiResponse<List<SkuResponse>> getBySpuId(
            @PathVariable @Positive(message = "商品ID必须大于0") Long spuId
    ) {
        return ApiResponse.success(productSkuService.getBySpuId(spuId));
    }

    @GetMapping("/api/admin/skus/{skuId}")
    public ApiResponse<SkuResponse> getById(
            @PathVariable @Positive(message = "SKU ID必须大于0") Long skuId
    ) {
        return ApiResponse.success(productSkuService.getById(skuId));
    }

    @PutMapping("/api/admin/skus/{skuId}")
    public ApiResponse<SkuResponse> update(
            @PathVariable @Positive(message = "SKU ID必须大于0") Long skuId,
            @Valid @RequestBody SkuUpdateRequest request
    ) {
        return ApiResponse.success(productSkuService.update(skuId, request));
    }
}
