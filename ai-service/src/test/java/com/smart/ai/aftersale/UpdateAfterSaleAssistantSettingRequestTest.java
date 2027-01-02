package com.smart.ai.aftersale;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UpdateAfterSaleAssistantSettingRequestTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void shouldAcceptOnlyCurrentAssistantModes() {
        for (String mode : new String[]{"PREVIEW", "SINGLE_AUTO", "ALL_AUTO", "DISABLED"}) {
            assertEquals(0, validator.validate(request(mode)).size());
        }
        assertEquals(1, validator.validate(request("REVIEW_ONLY")).size());
        assertEquals(1, validator.validate(request("AUTO")).size());
    }

    private UpdateAfterSaleAssistantSettingRequest request(String mode) {
        return new UpdateAfterSaleAssistantSettingRequest(mode, new BigDecimal("100.00"), 7, true, 0);
    }
}
