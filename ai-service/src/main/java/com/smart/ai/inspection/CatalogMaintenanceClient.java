package com.smart.ai.inspection;

import com.smart.common.api.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;

@FeignClient(name = "catalog-service", contextId = "catalogMaintenanceClient", path = "/api/internal/products/maintenance", configuration = InspectionApiConfiguration.class)
public interface CatalogMaintenanceClient {

    @PostMapping("/reindex")
    ApiResponse<ReindexResponse> reindex();
}
