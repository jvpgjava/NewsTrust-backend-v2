package com.newstrust.infrastructure.config;

import com.newstrust.domain.service.AnachronismDetector;
import com.newstrust.domain.service.AtomicClaimEvaluator;
import com.newstrust.domain.service.CohensKappaCalculator;
import com.newstrust.domain.service.CredibilityScoreCalculator;
import com.newstrust.domain.service.CrossVerificationScorer;
import com.newstrust.domain.service.TextHighlightDetector;
import com.newstrust.domain.service.UncertaintyAndCalibrationCalculator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Expõe os serviços de domínio (Java puro, sem dependência de Spring) como beans,
 * para que a camada de aplicação possa recebê-los via injeção de dependência sem
 * que o domínio em si precise de nenhuma anotação do framework.
 */
@Configuration
public class DomainConfig {

    @Bean
    public CredibilityScoreCalculator credibilityScoreCalculator() {
        return new CredibilityScoreCalculator();
    }

    @Bean
    public CrossVerificationScorer crossVerificationScorer() {
        return new CrossVerificationScorer();
    }

    @Bean
    public CohensKappaCalculator cohensKappaCalculator() {
        return new CohensKappaCalculator();
    }

    @Bean
    public TextHighlightDetector textHighlightDetector() {
        return new TextHighlightDetector();
    }

    @Bean
    public AnachronismDetector anachronismDetector() {
        return new AnachronismDetector();
    }

    @Bean
    public UncertaintyAndCalibrationCalculator uncertaintyAndCalibrationCalculator() {
        return new UncertaintyAndCalibrationCalculator();
    }

    @Bean
    public AtomicClaimEvaluator atomicClaimEvaluator() {
        return new AtomicClaimEvaluator();
    }
}
