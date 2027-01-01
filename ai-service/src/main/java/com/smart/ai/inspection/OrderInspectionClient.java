package com.smart.ai.inspection;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "order-service", contextId = "orderInspectionClient", path = "/api/internal/orders/inspection", configuration = InspectionApiConfiguration.class)
public interface OrderInspectionClient {

    @GetMapping("/after-sales")
    AfterSaleBacklogResponse afterSales(@RequestParam int staleHours, @RequestParam int limit);
}
