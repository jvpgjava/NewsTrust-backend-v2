package com.newstrust.application.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.port.in.GetAnalysisHistoryUseCase;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class GetAnalysisHistoryService implements GetAnalysisHistoryUseCase {

    private final NewsAnalysisRepositoryPort repository;

    public GetAnalysisHistoryService(NewsAnalysisRepositoryPort repository) {
        this.repository = repository;
    }

    @Override
    public Optional<NewsAnalysis> findById(UUID id) {
        return repository.findById(id);
    }

    @Override
    public List<NewsAnalysis> listRecent(String query, RiskLevel riskLevel, int limit) {
        int safeLimit = Math.max(1, Math.min(100, limit));
        String normQuery = (query == null || query.isBlank()) ? null : SafeText.normalizeForMatching(query);

        return repository.findAll().stream()
                .filter(a -> riskLevel == null || a.score().riskLevel() == riskLevel)
                .filter(a -> normQuery == null
                        || SafeText.normalizeForMatching(a.title()).contains(normQuery)
                        || SafeText.normalizeForMatching(a.sourceUrl() == null ? "" : a.sourceUrl()).contains(normQuery))
                .sorted(Comparator.comparing(NewsAnalysis::createdAt).reversed())
                .limit(safeLimit)
                .toList();
    }
}
