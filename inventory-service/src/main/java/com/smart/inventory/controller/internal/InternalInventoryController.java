package com.smart.inventory.controller.internal;

import com.smart.inventory.api.dto.InventoryAvailabilityRequest;
import com.smart.inventory.api.dto.InventoryAvailabilityResponse;
import com.smart.inventory.api.dto.InventoryReserveRequest;
import com.smart.inventory.api.dto.InventoryRestockRequest;
import com.smart.inventory.service.InventoryReservationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/internal/inventory")
public class InternalInventoryController {

    private final InventoryReservationService inventoryReservationService;

    public InternalInventoryController(InventoryReservationService inventoryReservationService) {
        this.inventoryReservationService = inventoryReservationService;
    }

    @PostMapping("/reservations")
    public void reserve(@Valid @RequestBody InventoryReserveRequest request) {
        inventoryReservationService.reserve(request);
    }

    @DeleteMapping("/reservations/{orderNo}")
    public void release(@PathVariable String orderNo) {
        inventoryReservationService.release(orderNo);
    }

    @PostMapping("/reservations/{orderNo}/deduction")
    public void deduct(@PathVariable String orderNo) {
        inventoryReservationService.deduct(orderNo);
    }

    @PostMapping("/restocks")
    public void restock(@Valid @RequestBody InventoryRestockRequest request) {
        inventoryReservationService.restock(request);
    }

    @PostMapping("/availability")
    public List<InventoryAvailabilityResponse> getAvailability(
            @Valid @RequestBody InventoryAvailabilityRequest request
    ) {
        return inventoryReservationService.getAvailability(request);
    }
}
