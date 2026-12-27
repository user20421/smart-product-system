package com.smart.product.api;

import com.smart.common.api.ApiResponse;
import com.smart.product.api.dto.PromotionWindowDTO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "catalog-service", contextId = "promotionClient", path = "/api/open/promotions", configuration = CatalogApiConfiguration.class)
public interface PromotionClient {

    @GetMapping("/current")
    ApiResponse<PromotionWindowDTO> getCurrentPromotion();
}
