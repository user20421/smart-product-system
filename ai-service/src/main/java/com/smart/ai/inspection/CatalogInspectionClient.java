package com.smart.ai.inspection;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

@FeignClient(name = "catalog-service", contextId = "catalogInspectionClient", path = "/api/internal/products/inspection", configuration = InspectionApiConfiguration.class)
public interface CatalogInspectionClient {

    @GetMapping("/search-consistency")
    SearchConsistencyResponse searchConsistency();
}
