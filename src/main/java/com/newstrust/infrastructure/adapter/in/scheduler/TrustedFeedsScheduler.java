package com.newstrust.infrastructure.adapter.in.scheduler;

import com.newstrust.domain.model.FeedSyncReport;
import com.newstrust.domain.port.in.SyncTrustedFeedsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Agendador periodico que mantem a base vetorial/hibrida (pgvector + tsvector) atualizada
 * com reportagens e checagens oficiais de veiculos consolidados e agencias IFCN.
 */
@Component
@ConditionalOnProperty(name = "newstrust.feeds.auto-sync.enabled", havingValue = "true")
public class TrustedFeedsScheduler {

    private static final Logger log = LoggerFactory.getLogger(TrustedFeedsScheduler.class);

    private final SyncTrustedFeedsUseCase syncTrustedFeedsUseCase;
    private final int maxPerFeed;

    public TrustedFeedsScheduler(
            SyncTrustedFeedsUseCase syncTrustedFeedsUseCase,
            @Value("${newstrust.feeds.auto-sync.max-per-feed:5}") int maxPerFeed
    ) {
        this.syncTrustedFeedsUseCase = syncTrustedFeedsUseCase;
        this.maxPerFeed = Math.max(1, Math.min(20, maxPerFeed));
    }

    @Scheduled(
            fixedDelayString = "${newstrust.feeds.auto-sync.interval-ms:21600000}",
            initialDelayString = "${newstrust.feeds.auto-sync.initial-delay-ms:60000}"
    )
    public void runScheduledSync() {
        try {
            FeedSyncReport report = syncTrustedFeedsUseCase.syncNow(maxPerFeed);
            log.info("RSS auto-sync concluido: fetched={}, indexed={}, skipped={}, sources={}",
                    report.fetchedCount(), report.indexedCount(), report.skippedDuplicates(),
                    report.syncedSources().size());
        } catch (Exception e) {
            log.warn("Falha no agendamento automatico de sincronizacao RSS: {}", e.getMessage());
        }
    }
}
