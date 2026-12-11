package com.minijira.dto;

import java.util.List;

public record IssueCursorPageResponse(
        List<IssueResponse> items,
        String nextCursor,
        boolean hasMore
) {
}
