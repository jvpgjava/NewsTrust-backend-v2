package com.newstrust.infrastructure.adapter.out.reputation;

import com.newstrust.domain.model.SourceReputation;
import com.newstrust.domain.port.out.SourceReputationPort;
import com.newstrust.infrastructure.cache.TtlCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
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
    private final RdapDomainAgeAdapter rdapDomainAgeAdapter;
    private final TtlCache<String, SourceReputation> cache = new TtlCache<>(Duration.ofMinutes(30), 1000);

    @Autowired
    public ScamAdviserReputationAdapter(RestClient.Builder restClientBuilder,
                                         @Value("${newstrust.reputation.scamadviser.base-url}") String baseUrl,
                                         @Value("${newstrust.reputation.scamadviser.api-key:}") String apiKey,
                                         CuratedBrazilianOutlets curatedOutlets,
                                         DomainReputationHeuristics domainHeuristics,
                                         RdapDomainAgeAdapter rdapDomainAgeAdapter) {
        this.restClient = restClientBuilder.baseUrl(baseUrl).build();
        this.apiKey = apiKey;
        this.curatedOutlets = curatedOutlets;
        this.domainHeuristics = domainHeuristics;
        this.rdapDomainAgeAdapter = rdapDomainAgeAdapter;
    }

    public ScamAdviserReputationAdapter(RestClient.Builder restClientBuilder,
                                         String baseUrl,
                                         String apiKey,
                                         CuratedBrazilianOutlets curatedOutlets,
                                         DomainReputationHeuristics domainHeuristics) {
        this(restClientBuilder, baseUrl, apiKey, curatedOutlets, domainHeuristics, null);
    }

    public ScamAdviserReputationAdapter(RestClient.Builder restClientBuilder,
                                         String baseUrl,
                                         String apiKey,
                                         CuratedBrazilianOutlets curatedOutlets) {
        this(restClientBuilder, baseUrl, apiKey, curatedOutlets, new DomainReputationHeuristics(curatedOutlets), null);
    }

    @Override
    public SourceReputation lookup(String domain) {
        String key = domain == null ? "" : domain.trim().toLowerCase(Locale.ROOT);
        Optional<SourceReputation> cached = cache.get(key);
        if (cached.isPresent()) {
            return cached.get();
        }

        SourceReputation resolved;
        if (curatedOutlets.isSatireDomain(domain)) {
            resolved = domainHeuristics.evaluate(domain);
        } else {
            SourceReputation scamAdviserResult = lookupScamAdviser(domain);
            OptionalDouble curatedScore = curatedOutlets.reputationFor(domain);
            if (curatedScore.isPresent()) {
                resolved = blendWithCuratedList(scamAdviserResult, curatedScore);
            } else {
                SourceReputation heuristic = domainHeuristics.evaluate(domain);
                resolved = blendWithHeuristics(scamAdviserResult, heuristic);
                if (rdapDomainAgeAdapter != null && !"institucional".equals(resolved.category())) {
                    resolved = applyRdapAge(resolved, rdapDomainAgeAdapter.lookupDomainAge(domain));
                }
            }
        }
        cache.put(key, resolved);
        return resolved;
    }

    static SourceReputation applyRdapAge(SourceReputation base, Optional<RdapDomainAgeAdapter.AgeAssessment> ageOpt) {
        if (ageOpt == null || ageOpt.isEmpty()) {
            return base;
        }
        RdapDomainAgeAdapter.AgeAssessment age = ageOpt.get();
        double adjusted = Math.max(5.0, Math.min(100.0, base.reputationScore() + age.scoreDelta()));
        List<String> signals = new ArrayList<>(base.signals());
        signals.add(age.signal());
        return new SourceReputation(base.domain(), adjusted, categoryFor(adjusted), List.copyOf(signals));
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
