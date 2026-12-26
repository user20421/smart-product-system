package com.smart.product.api;

import com.smart.product.api.dto.SkuDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "catalog-service", path = "/api/internal/products", configuration = CatalogApiConfiguration.class)
public interface ProductClient {

    @GetMapping("/skus/{skuId}")
    SkuDTO getSku(@PathVariable("skuId") Long skuId);
}
