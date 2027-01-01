package com.smart.inventory.controller.internal;

import com.smart.inventory.inspection.InventoryInspectionService;
import com.smart.inventory.inspection.InventoryRiskResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/inventory/inspection")
public class InternalInventoryInspectionController {

    private final InventoryInspectionService inspectionService;

    public InternalInventoryInspectionController(InventoryInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping("/risks")
    public InventoryRiskResponse risks(@RequestParam int days, @RequestParam int limit) {
        return inspectionService.risks(days, limit);
    }
}
