package com.smart.ai.inspection;

import java.util.List;

public record InspectionReport(
        String status,
        String riskLevel,
        String generatedAt,
        Long requestedBy,
        String summary,
        List<InspectionSourceReport> sources
) {
}
