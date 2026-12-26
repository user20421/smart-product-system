package com.smart.order.infrastructure.client;

import com.smart.order.infrastructure.client.dto.InventoryReserveRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "inventory-service", path = "/api/internal/inventory")
public interface InventoryClient {

    @PostMapping("/reservations")
    void reserve(@RequestBody InventoryReserveRequest request);

    @DeleteMapping("/reservations/{orderNo}")
    void release(@PathVariable("orderNo") String orderNo);

    @PostMapping("/reservations/{orderNo}/deduction")
    void deduct(@PathVariable("orderNo") String orderNo);
}
