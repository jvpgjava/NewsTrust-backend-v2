package com.newstrust.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * Relatorio da sincronizacao de feeds RSS oficiais na base RAG.
 */
public record FeedSyncReport(
        int fetchedCount,
        int indexedCount,
        int skippedDuplicates,
        List<String> syncedSources,
        Instant syncedAt
) {
}
