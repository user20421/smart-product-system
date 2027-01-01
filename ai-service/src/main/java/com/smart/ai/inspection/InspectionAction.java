package com.smart.ai.inspection;

import java.util.Map;

public record InspectionAction(
        String actionId,
        String type,
        String status,
        String message,
        Map<String, Object> preview,
        Map<String, Object> result,
        String createdAt,
        String expiresAt,
        String startedAt,
        boolean attempted
) {
}
