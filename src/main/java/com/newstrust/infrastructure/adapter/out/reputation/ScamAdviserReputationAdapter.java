package com.newstrust.infrastructure.adapter.out.reputation;

import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.port.out.SourceReputationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

/**
 * Consulta a reputacao de um dominio combinando tres sinais auditaveis:
 * 1) ScamAdviser (quando a chave de API esta configurada e responde);
 * 2) Lista curada de veiculos jornalisticos e checadores ({@link CuratedBrazilianOutlets});
 * 3) Heuristica estrutural de dominio ({@link DomainReputationHeuristics}): portais de
 *    satira, dominios institucionais (.gov.br/.edu.br), imitacao de marcas e TLDs de risco.
 */
@Component
public class ScamAdviserReputationAdapter implements SourceReputationPort {

    private static final Logger log = LoggerFactory.getLogger(ScamAdviserReputationAdapter.class);
    private static final String CURATED_LIST_SIGNAL =
            "Domínio consta na lista curada de veículos jornalísticos e agências de checagem consolidados.";

    private final RestClient restClient;
    private final String apiKey;
    private final CuratedBrazilianOutlets curatedOutlets;
    private final DomainReputationHeuristics domainHeuristics;

    @Autowired
    public ScamAdviserReputationAdapter(RestClient.Builder restClientBuilder,
                                         @Value("${newstrust.reputation.scamadviser.base-url}") String baseUrl,
                                         @Value("${newstrust.reputation.scamadviser.api-key:}") String apiKey,
                                         CuratedBrazilianOutlets curatedOutlets,
                                         DomainReputationHeuristics domainHeuristics) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.curatedOutlets = curatedOutlets;
        this.domainHeuristics = domainHeuristics;
    }

    public ScamAdviserReputationAdapter(RestClient.Builder restClientBuilder,
                                         String baseUrl,
                                         String apiKey,
                                         CuratedBrazilianOutlets curatedOutlets) {
        this(restClientBuilder, baseUrl, apiKey, curatedOutlets, new DomainReputationHeuristics(curatedOutlets));
    }

    @Override
    public SourceReputation lookup(String domain) {
        if (curatedOutlets.isSatireDomain(domain)) {
            return domainHeuristics.evaluate(domain);
        }

        SourceReputation scamAdviserResult = lookupScamAdviser(domain);
        OptionalDouble curatedScore = curatedOutlets.reputationFor(domain);
        if (curatedScore.isPresent()) {
            return blendWithCuratedList(scamAdviserResult, curatedScore);
        }

        SourceReputation heuristic = domainHeuristics.evaluate(domain);
        return blendWithHeuristics(scamAdviserResult, heuristic);
    }

    /**
     * Pura, sem IO - separada de {@link #lookup(String)} para ser testavel sem
     * precisar mockar a cadeia fluente do {@link RestClient}.
     */
    static SourceReputation blendWithCuratedList(SourceReputation scamAdviserResult, OptionalDouble curatedScore) {
        if (curatedScore.isEmpty() || curatedScore.getAsDouble() <= scamAdviserResult.reputationScore()) {
            return scamAdviserResult;
        }

        double blended = curatedScore.getAsDouble();
        List<String> signals = new ArrayList<>(scamAdviserResult.signals());
        signals.add(0, CURATED_LIST_SIGNAL);
        return new SourceReputation(scamAdviserResult.domain(), blended, categoryFor(blended), signals);
    }

    static SourceReputation blendWithHeuristics(SourceReputation scamAdviserResult, SourceReputation heuristic) {
        if (heuristic == null || heuristic.signals().isEmpty()) {
            return scamAdviserResult;
        }
        List<String> mergedSignals = new ArrayList<>(scamAdviserResult.signals());
        for (String signal : heuristic.signals()) {
            if (!mergedSignals.contains(signal)) {
                mergedSignals.add(signal);
            }
        }
        // Se o ScamAdviser caiu no baseline neutro sem sinais, adota o score heuristico estrutural.
        boolean scamWasNeutral = scamAdviserResult.signals().isEmpty()
                && Math.abs(scamAdviserResult.reputationScore() - 50.0) < 1e-6;
        double finalScore = scamWasNeutral
                ? heuristic.reputationScore()
                : Math.min(scamAdviserResult.reputationScore(), heuristic.reputationScore());
        String category = "satira".equals(heuristic.category()) || "institucional".equals(heuristic.category())
                ? heuristic.category()
                : categoryFor(finalScore);
        return new SourceReputation(scamAdviserResult.domain(), finalScore, category, List.copyOf(mergedSignals));
    }

    private SourceReputation lookupScamAdviser(String domain) {
        if (apiKey == null || apiKey.isBlank()) {
            log.debug("Nenhuma chave da API do ScamAdviser configurada; usando baseline neutro para {}", domain);
            return SourceReputation.neutral(domain);
        }

        try {
            ScamAdviserResponse response = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path("/v2/trust/single").queryParam("url", domain).build())
                    .header("x-api-key", apiKey)
                    .retrieve()
                    .body(ScamAdviserResponse.class);

            if (response == null || response.trustScore() == null) {
                return SourceReputation.neutral(domain);
            }

            double score = Math.max(0.0, Math.min(100.0, response.trustScore()));
            List<String> signals = response.riskFactors() == null ? List.of() : response.riskFactors();
            return new SourceReputation(domain, score, categoryFor(score), signals);
        } catch (Exception e) {
            log.warn("Falha ao consultar reputacao no ScamAdviser para {}; usando baseline neutro", domain, e);
            return SourceReputation.neutral(domain);
        }
    }

    private static String categoryFor(double score) {
        return DomainReputationHeuristics.categoryFor(score);
    }
}
