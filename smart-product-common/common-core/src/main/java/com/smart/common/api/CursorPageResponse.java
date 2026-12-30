package com.smart.common.api;

import java.util.List;

public record CursorPageResponse<T>(List<T> records, String nextCursor, boolean hasMore) {
}
