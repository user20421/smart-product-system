package com.smart.search.inspection;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record MaintenanceAuditRequest(
        @NotBlank @Size(max = 64) String actionId,
        @NotBlank @Size(max = 32) String type,
        @NotBlank @Size(max = 32) String status,
        @Size(max = 500) String message,
        Map<String, Object> preview,
        Map<String, Object> result,
        String createdAt,
        String expiresAt,
        String startedAt,
        Boolean attempted
) {
}
