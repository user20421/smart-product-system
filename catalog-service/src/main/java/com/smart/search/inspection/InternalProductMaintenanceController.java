package com.smart.search.inspection;

import com.smart.common.api.ApiResponse;
import com.smart.product.service.ProductService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/products/maintenance")
public class InternalProductMaintenanceController {

    private final ProductService productService;

    public InternalProductMaintenanceController(ProductService productService) {
        this.productService = productService;
    }

    @PostMapping("/reindex")
    public ApiResponse<ReindexResponse> reindex() {
        return ApiResponse.success(new ReindexResponse(productService.reindexAll()));
    }
}
