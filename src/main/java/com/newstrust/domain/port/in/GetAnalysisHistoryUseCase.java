package com.newstrust.domain.port.in;

import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.model.RiskLevel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GetAnalysisHistoryUseCase {

    Optional<NewsAnalysis> findById(UUID id);

    List<NewsAnalysis> listRecent(String query, RiskLevel riskLevel, int limit);
}
