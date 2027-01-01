package com.smart.search.inspection;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/internal/products/inspection")
public class InternalSearchConsistencyController {

    private final SearchConsistencyService inspectionService;

    public InternalSearchConsistencyController(SearchConsistencyService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping("/search-consistency")
    public SearchConsistencyResponse inspect() {
        return inspectionService.inspect();
    }
}
