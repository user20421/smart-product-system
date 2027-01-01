package com.smart.search.inspection;

public record SearchConsistencyResponse(
        String backend,
        long mysqlOnShelfCount,
        long elasticsearchDocumentCount,
        long difference,
        long outboxPendingCount
) {
}
