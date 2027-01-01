package com.smart.ai.inspection;

import java.util.List;
import java.util.Map;

public record InspectionSourceReport(
        String source,
        String status,
        String error,
        List<Map<String, Object>> findings
) {
}
