package com.smart.order.controller.internal;

import com.smart.order.inspection.AfterSaleBacklogResponse;
import com.smart.order.inspection.AfterSaleInspectionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/orders/inspection")
public class InternalAfterSaleInspectionController {

    private final AfterSaleInspectionService inspectionService;

    public InternalAfterSaleInspectionController(AfterSaleInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping("/after-sales")
    public AfterSaleBacklogResponse afterSales(@RequestParam int staleHours, @RequestParam int limit) {
        return inspectionService.backlog(staleHours, limit);
    }
}
