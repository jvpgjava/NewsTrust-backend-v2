package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.FeedSyncReport;

import java.time.Instant;
import java.util.List;

public record FeedSyncResponse(
        int fetchedCount,
        int indexedCount,
        int skippedDuplicates,
        List<String> syncedSources,
        Instant syncedAt
) {

    public static FeedSyncResponse from(FeedSyncReport report) {
        return new FeedSyncResponse(
                report.fetchedCount(),
                report.indexedCount(),
                report.skippedDuplicates(),
                report.syncedSources(),
                report.syncedAt()
        );
    }
}
