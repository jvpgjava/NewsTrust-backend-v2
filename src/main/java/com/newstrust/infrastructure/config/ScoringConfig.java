package com.newstrust.infrastructure.config;

import com.newstrust.domain.model.ScoreWeights;
import com.newstrust.domain.service.ScoringProfileRegistry;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
@EnableConfigurationProperties(ScoringProperties.class)
public class ScoringConfig {

    @Bean
    public ScoringProfileRegistry scoringProfileRegistry(ScoringProperties properties) {
        Map<String, ScoreWeights> resolved = new LinkedHashMap<>();
        properties.getProfiles().forEach((name, profile) -> resolved.put(
                name,
                new ScoreWeights(
                        profile.getReputationWeight(),
                        profile.getTextualConsistencyWeight(),
                        profile.getCrossVerificationWeight(),
                        profile.getDisseminationWeight()
                )
        ));
        return new ScoringProfileRegistry(properties.getActiveProfile(), resolved);
    }

    /**
     * Mantem o bean ScoreWeights para compatibilidade com consumidores que
     * dependem diretamente do perfil padrao ativo.
     */
    @Bean
    public ScoreWeights activeScoreWeights(ScoringProfileRegistry registry) {
        return registry.resolve(null).weights();
    }
}
