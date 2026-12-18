package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.NewsAnalysis;
import com.newstrust.domain.port.out.NewsAnalysisRepositoryPort;
import com.newstrust.infrastructure.event.NewsAnalysisCreatedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Component
@Transactional(readOnly = true)
public class NewsAnalysisPersistenceAdapter implements NewsAnalysisRepositoryPort {

    private final NewsAnalysisJpaRepository jpaRepository;
    private final ApplicationEventPublisher eventPublisher;

    public NewsAnalysisPersistenceAdapter(NewsAnalysisJpaRepository jpaRepository,
                                           ApplicationEventPublisher eventPublisher) {
        this.jpaRepository = jpaRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public NewsAnalysis save(NewsAnalysis newsAnalysis) {
        NewsAnalysisEntity saved = jpaRepository.save(NewsAnalysisEntity.fromDomain(newsAnalysis));
        NewsAnalysis domain = saved.toDomain();
        eventPublisher.publishEvent(new NewsAnalysisCreatedEvent(domain));
        return domain;
    }

    @Override
    public Optional<NewsAnalysis> findById(UUID id) {
        return jpaRepository.findById(id).map(NewsAnalysisEntity::toDomain);
    }

    @Override
    public List<NewsAnalysis> findAll() {
        return jpaRepository.findAll().stream().map(NewsAnalysisEntity::toDomain).toList();
    }

    @Override
    public boolean existsBySourceUrlOrTitle(String sourceUrl, String title) {
        if (sourceUrl != null && !sourceUrl.isBlank() && jpaRepository.existsBySourceUrl(sourceUrl)) {
            return true;
        }
        return title != null && !title.isBlank() && jpaRepository.existsByTitleIgnoreCase(title);
    }
}
