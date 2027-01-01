package com.smart.ai.inspection;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "inventory-service", contextId = "inventoryInspectionClient", path = "/api/internal/inventory/inspection", configuration = InspectionApiConfiguration.class)
public interface InventoryInspectionClient {

    @GetMapping("/risks")
    InventoryRiskResponse risks(@RequestParam int days, @RequestParam int limit);
}
