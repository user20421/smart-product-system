package com.smart.search.inspection;

public record SearchMismatchResponse(
        Long productId,
        String reason,
        String mysqlUpdatedAt,
        String elasticsearchUpdatedAt
) {
}
