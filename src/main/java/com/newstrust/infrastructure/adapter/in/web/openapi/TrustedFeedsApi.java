package com.newstrust.infrastructure.adapter.in.web.openapi;

import com.newstrust.infrastructure.adapter.in.web.dto.FeedSyncResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Feeds de Checagem (RAG)", description = "Sincronizacao de feeds RSS oficiais para manter o RAG atualizado com breaking news e checagens")
@RequestMapping("/api/feeds")
public interface TrustedFeedsApi {

    @Operation(summary = "Sincroniza feeds RSS oficiais de agencias de checagem e jornalismo de referencia no pgvector")
    @PostMapping("/sync")
    FeedSyncResponse syncFeeds(@RequestParam(defaultValue = "5") int maxPerFeed);
}
