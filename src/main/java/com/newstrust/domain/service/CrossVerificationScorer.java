package com.newstrust.domain.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.CrossVerificationResult;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.model.RiskLevel;
import com.newstrust.domain.model.SimilarNewsMatch;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Calcula o fator V (verificacao cruzada) combinando:
 * 1) Evidencias internas (RAG/pgvector), com dois guardrails de precisao:
 *    - limiar minimo de similaridade ({@value #MIN_INTERNAL_SIMILARITY}) para evitar que
 *      noticias nao relacionadas contaminem o score;
 *    - exclusao de duplicatas/autovazamento ({@value #DUPLICATE_SIMILARITY_CUTOFF} ou titulo
 *      identico), enderecando diretamente a limitacao documentada nas Secoes 3.4 e 4.4 do artigo.
 * 2) Evidencias externas de veiculos consolidados e agencias de checagem em allowlist,
 *    considerando o posicionamento (stance: CONFIRMS, CONTRADICTS, DEBUNKS) e a diversidade
 *    de dominios independentes.
 */
public class CrossVerificationScorer {

    public static final double NEUTRAL_BASELINE = 50.0;
    public static final double MIN_INTERNAL_SIMILARITY = 0.72;
    public static final double DUPLICATE_SIMILARITY_CUTOFF = 0.985;

    /**
     * Metodo simples (mantido para compatibilidade com chamadas que avaliam apenas matches ja filtrados).
     */
    public double score(List<SimilarNewsMatch> similarMatches) {
        if (similarMatches == null || similarMatches.isEmpty()) {
            return NEUTRAL_BASELINE;
        }

        double weightedSum = 0.0;
        double weightTotal = 0.0;
        for (SimilarNewsMatch match : similarMatches) {
            double corroboration = corroborationValue(match.riskLevel());
            weightedSum += match.cosineSimilarity() * corroboration;
            weightTotal += match.cosineSimilarity();
        }

        if (weightTotal == 0.0) {
            return NEUTRAL_BASELINE;
        }

        double normalized = (weightedSum / weightTotal) * 100.0;
        return clamp(normalized);
    }

    /**
     * Calculo completo e auditavel do fator V combinando RAG filtrado contra vazamento
     * e evidencias externas com stance.
     */
    public CrossVerificationResult scoreDetailed(
            String submittedTitle,
            List<SimilarNewsMatch> internalMatches,
            List<ExternalEvidence> externalEvidence
    ) {
        String normalizedSubmittedTitle = SafeText.normalizeForMatching(submittedTitle);
        List<String> notes = new ArrayList<>();

        List<SimilarNewsMatch> filteredInternal = filterInternalMatches(
                normalizedSubmittedTitle, internalMatches, notes);

        List<ExternalEvidence> relevantExternal = externalEvidence == null
                ? List.of()
                : externalEvidence.stream()
                .filter(e -> e.stance() != EvidenceStance.UNRELATED)
                .toList();

        Double externalScore = scoreExternalEvidence(relevantExternal, notes);
        Double internalScore = filteredInternal.isEmpty() ? null : score(filteredInternal);

        if (externalScore == null && internalScore == null) {
            notes.add("Nenhuma evidência externa decisiva ou notícia similar relevante encontrada; aplicado baseline neutro (50/100).");
            return new CrossVerificationResult(NEUTRAL_BASELINE, true, filteredInternal, relevantExternal, notes);
        }

        double finalScore;
        if (externalScore != null && internalScore != null) {
            // Se ha desmentido categorico de agencia de checagem, ele domina o fator V
            boolean hasDebunk = relevantExternal.stream().anyMatch(e -> e.stance() == EvidenceStance.DEBUNKS);
            finalScore = hasDebunk
                    ? Math.min(externalScore, 0.85 * externalScore + 0.15 * internalScore)
                    : 0.75 * externalScore + 0.25 * internalScore;
            notes.add("Fator V combinado a partir de evidências externas verificadas e histórico interno relevante.");
        } else if (externalScore != null) {
            finalScore = externalScore;
        } else {
            finalScore = internalScore;
            notes.add("Fator V calculado a partir de " + filteredInternal.size()
                    + " notícia(s) similar(es) relevante(s) na base interna.");
        }

        return new CrossVerificationResult(clamp(finalScore), false, filteredInternal, relevantExternal, notes);
    }

    private List<SimilarNewsMatch> filterInternalMatches(
            String normalizedSubmittedTitle,
            List<SimilarNewsMatch> matches,
            List<String> notes
    ) {
        if (matches == null || matches.isEmpty()) {
            return List.of();
        }
        List<SimilarNewsMatch> filtered = new ArrayList<>();
        int excludedDuplicates = 0;
        for (SimilarNewsMatch match : matches) {
            if (match.cosineSimilarity() < MIN_INTERNAL_SIMILARITY) {
                continue;
            }
            String matchTitle = SafeText.normalizeForMatching(match.title());
            boolean isSelfOrDuplicate = match.cosineSimilarity() >= DUPLICATE_SIMILARITY_CUTOFF
                    || (!normalizedSubmittedTitle.isBlank() && normalizedSubmittedTitle.equals(matchTitle));
            if (isSelfOrDuplicate) {
                excludedDuplicates++;
                continue;
            }
            filtered.add(match);
        }
        if (excludedDuplicates > 0) {
            notes.add("Excluída(s) " + excludedDuplicates
                    + " correspondência(s) duplicada(s) da base interna para evitar autovazamento (self-corroboration).");
        }
        return filtered;
    }

    private Double scoreExternalEvidence(List<ExternalEvidence> evidence, List<String> notes) {
        if (evidence == null || evidence.isEmpty()) {
            return null;
        }

        Set<String> debunkDomains = new HashSet<>();
        Set<String> contradictDomains = new HashSet<>();
        Set<String> confirmDomains = new HashSet<>();
        int factCheckerDebunks = 0;
        int factCheckerConfirms = 0;

        for (ExternalEvidence item : evidence) {
            String domain = item.domain().toLowerCase(Locale.ROOT);
            switch (item.stance()) {
                case DEBUNKS -> {
                    debunkDomains.add(domain);
                    if (item.factCheckingAgency()) {
                        factCheckerDebunks++;
                    }
                }
                case CONTRADICTS -> contradictDomains.add(domain);
                case CONFIRMS -> {
                    confirmDomains.add(domain);
                    if (item.factCheckingAgency()) {
                        factCheckerConfirms++;
                    }
                }
                case INCONCLUSIVE, UNRELATED -> {
                    // Nao altera o score decisivo
                }
            }
        }

        int negativeCount = debunkDomains.size() + contradictDomains.size();
        int positiveCount = confirmDomains.size();

        if (negativeCount == 0 && positiveCount == 0) {
            return null;
        }

        // Desmentido por agencia de checagem tem peso maximo contra o boato
        if (factCheckerDebunks > 0 && positiveCount == 0) {
            double score = factCheckerDebunks >= 2 ? 5.0 : 12.0;
            notes.add("Desmentido identificado em " + factCheckerDebunks
                    + " agência(s) de checagem de fatos (" + String.join(", ", debunkDomains) + ").");
            return score;
        }

        if (negativeCount > 0 && positiveCount == 0) {
            double score = negativeCount >= 2 ? 15.0 : 25.0;
            notes.add("Contradição ou desmentido encontrado em " + negativeCount
                    + " fonte(s) independente(s).");
            return score;
        }

        if (positiveCount > 0 && negativeCount == 0) {
            double score;
            if (positiveCount >= 3 || factCheckerConfirms >= 2) {
                score = 95.0;
            } else if (positiveCount == 2 || factCheckerConfirms == 1) {
                score = 90.0;
            } else {
                score = 82.0;
            }
            notes.add("Corroboração encontrada em " + positiveCount
                    + " fonte(s) jornalística(s) ou de checagem independente(s) ("
                    + String.join(", ", confirmDomains) + ").");
            return score;
        }

        // Evidencias divergentes (confirmacoes e contradicoes simultaneas) -> faixa de atencao
        double ratio = (double) positiveCount / (positiveCount + negativeCount * (factCheckerDebunks > 0 ? 2.0 : 1.0));
        double score = clamp(15.0 + ratio * 60.0);
        notes.add("Evidências externas divergentes (" + positiveCount + " confirmação(ões) vs. "
                + negativeCount + " contradição(ões)/desmentido(s)); recomenda-se leitura lateral cuidadosa.");
        return score;
    }

    private static double corroborationValue(RiskLevel riskLevel) {
        return switch (riskLevel) {
            case LOW_RISK -> 1.0;
            case ATTENTION -> 0.5;
            case HIGH_RISK -> 0.0;
        };
    }

    private static double clamp(double value) {
        return Math.max(0.0, Math.min(100.0, value));
    }
}
