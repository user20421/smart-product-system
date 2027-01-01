package com.smart.ai.inspection;

import java.util.List;

public record SearchConsistencyResponse(
        String backend,
        long mysqlOnShelfCount,
        long elasticsearchDocumentCount,
        long difference,
        long outboxPendingCount,
        long sampleCheckedCount,
        long sampleMismatchCount,
        List<SearchMismatchResponse> sampleMismatches
) {
}
