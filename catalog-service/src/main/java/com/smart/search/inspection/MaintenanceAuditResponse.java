package com.smart.search.inspection;

import java.time.LocalDateTime;
import java.util.Map;

public record MaintenanceAuditResponse(
        Long auditId,
        String actionId,
        Long adminId,
        String type,
        String status,
        String message,
        Map<String, Object> preview,
        Map<String, Object> result,
        String actionCreatedAt,
        String expiresAt,
        String startedAt,
        boolean attempted,
        LocalDateTime recordedAt
) {
}
