package com.newstrust.infrastructure.adapter.out.websearch;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.port.out.ExternalVerificationPort;
import com.newstrust.infrastructure.cache.TtlCache;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Orquestra a verificacao cruzada externa combinando:
 * 1) Google Fact Check Tools API (ClaimReview estruturado de checadores oficiais);
 * 2) Busca em allowlist de veiculos jornalisticos e agencias de checagem;
 * 3) Juiz semantico de stance via LLM (captura negacoes e contradicoes sutis);
 * 4) Cache TTL em memoria para evitar consultas duplicadas.
 */
@Component
@Primary
public class CompositeExternalVerificationAdapter implements ExternalVerificationPort {

    private final GoogleFactCheckAdapter googleFactCheckAdapter;
    private final AllowlistNewsSearchAdapter allowlistNewsSearchAdapter;
    private final LangChainStanceVerifier stanceVerifier;
    private final boolean stanceLlmEnabled;
    private final TtlCache<String, List<ExternalEvidence>> cache;

    public CompositeExternalVerificationAdapter(
            GoogleFactCheckAdapter googleFactCheckAdapter,
            AllowlistNewsSearchAdapter allowlistNewsSearchAdapter,
            LangChainStanceVerifier stanceVerifier,
            @Value("${newstrust.verification.stance-llm.enabled:true}") boolean stanceLlmEnabled,
            @Value("${newstrust.cache.verification-ttl-minutes:15}") long ttlMinutes
    ) {
        this.googleFactCheckAdapter = googleFactCheckAdapter;
        this.allowlistNewsSearchAdapter = allowlistNewsSearchAdapter;
        this.stanceVerifier = stanceVerifier;
        this.stanceLlmEnabled = stanceLlmEnabled;
        this.cache = new TtlCache<>(Duration.ofMinutes(Math.max(1, ttlMinutes)), 500);
    }

    @Override
    public List<ExternalEvidence> searchEvidence(String title, String content, int maxResults) {
        if (maxResults <= 0 || title == null || title.isBlank()) {
            return List.of();
        }
        String cacheKey = SafeText.normalizeForMatching(title) + "|" + maxResults;
        Optional<List<ExternalEvidence>> cached = cache.get(cacheKey);
        if (cached.isPresent()) {
            return cached.get();
        }

        Map<String, ExternalEvidence> merged = new LinkedHashMap<>();
        for (ExternalEvidence item : googleFactCheckAdapter.search(title, content, maxResults)) {
            merged.putIfAbsent(item.url(), item);
        }

        if (merged.size() < maxResults) {
            for (ExternalEvidence item : allowlistNewsSearchAdapter.searchEvidence(title, content, maxResults)) {
                merged.putIfAbsent(item.url(), item);
                if (merged.size() >= maxResults) {
                    break;
                }
            }
        }

        List<ExternalEvidence> collected = new ArrayList<>(merged.values());
        if (collected.isEmpty()) {
            return List.of();
        }

        List<ExternalEvidence> result = stanceLlmEnabled
                ? stanceVerifier.refineStances(title, content, collected)
                : List.copyOf(collected);

        cache.put(cacheKey, result);
        return result;
    }
}
