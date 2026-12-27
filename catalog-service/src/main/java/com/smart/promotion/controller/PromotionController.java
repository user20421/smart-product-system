package com.smart.promotion.controller;

import com.smart.common.api.ApiResponse;
import com.smart.promotion.controller.response.PromotionWindowResponse;
import com.smart.promotion.service.PromotionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/open/promotions")
public class PromotionController {

    private final PromotionService promotionService;

    public PromotionController(PromotionService promotionService) {
        this.promotionService = promotionService;
    }

    @GetMapping("/current")
    public ApiResponse<PromotionWindowResponse> current() {
        return ApiResponse.success(promotionService.getCurrentPromotion());
    }
}
