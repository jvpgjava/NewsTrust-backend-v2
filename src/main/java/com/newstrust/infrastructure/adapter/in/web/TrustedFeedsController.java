package com.newstrust.infrastructure.adapter.in.web;

import com.newstrust.domain.port.in.SyncTrustedFeedsUseCase;
import com.newstrust.infrastructure.adapter.in.web.dto.FeedSyncResponse;
import com.newstrust.infrastructure.adapter.in.web.openapi.TrustedFeedsApi;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class TrustedFeedsController implements TrustedFeedsApi {

    private final SyncTrustedFeedsUseCase syncTrustedFeedsUseCase;

    public TrustedFeedsController(SyncTrustedFeedsUseCase syncTrustedFeedsUseCase) {
        this.syncTrustedFeedsUseCase = syncTrustedFeedsUseCase;
    }

    @Override
    public FeedSyncResponse syncFeeds(int maxPerFeed) {
        return FeedSyncResponse.from(syncTrustedFeedsUseCase.syncNow(maxPerFeed));
    }
}
