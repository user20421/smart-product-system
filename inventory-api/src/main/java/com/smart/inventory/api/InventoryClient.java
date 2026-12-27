package com.smart.inventory.api;

import com.smart.inventory.api.dto.InventoryAvailabilityRequest;
import com.smart.inventory.api.dto.InventoryAvailabilityResponse;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import org.springframework.cloud.openfeign.FeignClient;

import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "inventory-service", path = "/api/internal/inventory", configuration = InventoryApiConfiguration.class)
public interface InventoryClient {

    @PostMapping("/reservations")
    void reserve(@RequestBody InventoryReserveRequest request);

    @DeleteMapping("/reservations/{orderNo}")
    void release(@PathVariable("orderNo") String orderNo);

    @PostMapping("/reservations/{orderNo}/deduction")
    void deduct(@PathVariable("orderNo") String orderNo);

    @PostMapping("/restocks")
    void restock(@RequestBody InventoryRestockRequest request);

    @PostMapping("/availability")
    List<InventoryAvailabilityResponse> getAvailability(@RequestBody InventoryAvailabilityRequest request);
}
