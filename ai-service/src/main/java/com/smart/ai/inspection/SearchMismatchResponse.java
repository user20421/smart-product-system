package com.smart.ai.inspection;

public record SearchMismatchResponse(
        Long productId,
        String reason,
        String mysqlUpdatedAt,
        String elasticsearchUpdatedAt
) {
}
