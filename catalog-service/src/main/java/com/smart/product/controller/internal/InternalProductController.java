package com.smart.product.controller.internal;

import com.smart.product.api.dto.SkuDTO;
import com.smart.product.service.ProductSkuService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/products")
public class InternalProductController {

    private final ProductSkuService productSkuService;

    public InternalProductController(ProductSkuService productSkuService) {
        this.productSkuService = productSkuService;
    }

    @GetMapping("/skus/{skuId}")
    public SkuDTO getSku(@PathVariable Long skuId) {
        return productSkuService.getInternalSku(skuId);
    }
}
