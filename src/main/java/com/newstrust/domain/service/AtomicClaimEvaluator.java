package com.newstrust.domain.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.AtomicClaim;
import com.newstrust.domain.model.ClaimVerdict;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Avalia individualmente cada alegacao atomica contra o conjunto de evidencias externas
 * verificadas, atribuindo um {@link ClaimVerdict} auditavel por alegacao.
 */
public class AtomicClaimEvaluator {

    private static final Set<String> STOPWORDS = Set.of(
            "para", "como", "sobre", "entre", "apos", "antes", "ainda", "pelo", "pela",
            "pelos", "pelas", "com", "sem", "mais", "menos", "muito", "esta", "este",
            "isso", "esse", "essa", "aqui", "onde", "quando", "porque", "que", "uma",
            "dos", "das", "nos", "nas", "foi", "sao", "ser", "the", "and", "for", "with"
    );

    public List<AtomicClaim> evaluate(List<String> decomposedClaims, List<ExternalEvidence> evidence) {
        if (decomposedClaims == null || decomposedClaims.isEmpty()) {
            return List.of();
        }
        List<ExternalEvidence> usable = evidence == null ? List.of() : evidence;
        List<AtomicClaim> results = new ArrayList<>(decomposedClaims.size());

        for (String claim : decomposedClaims) {
            if (claim == null || claim.isBlank()) {
                continue;
            }
            if (TextHighlightDetector.isLikelyOpinion(claim)) {
                results.add(new AtomicClaim(
                        claim, false, ClaimVerdict.OPINION_ONLY,
                        "Trecho de caráter opinativo ou valorativo (não verificável como fato objetivo).",
                        "", ""
                ));
                continue;
            }

            List<ExternalEvidence> matching = findMatchingEvidence(claim, usable);
            if (matching.isEmpty()) {
                results.add(new AtomicClaim(
                        claim, true, ClaimVerdict.UNVERIFIED,
                        "Nenhuma evidência externa independente encontrada especificamente para esta alegação.",
                        "", ""
                ));
                continue;
            }

            ExternalEvidence strongestRefute = matching.stream()
                    .filter(e -> e.stance() == EvidenceStance.DEBUNKS || e.stance() == EvidenceStance.CONTRADICTS)
                    .findFirst().orElse(null);
            ExternalEvidence strongestConfirm = matching.stream()
                    .filter(e -> e.stance() == EvidenceStance.CONFIRMS)
                    .findFirst().orElse(null);

            if (strongestRefute != null && strongestConfirm != null) {
                results.add(new AtomicClaim(
                        claim, true, ClaimVerdict.DISPUTED,
                        "Evidências divergentes encontradas (" + strongestRefute.domain() + " vs. " + strongestConfirm.domain() + ").",
                        strongestRefute.url(), strongestRefute.domain()
                ));
            } else if (strongestRefute != null) {
                String label = strongestRefute.stance() == EvidenceStance.DEBUNKS
                        ? "Desmentida por checagem de fatos em " + strongestRefute.domain() + "."
                        : "Contradita por reportagem independente em " + strongestRefute.domain() + ".";
                results.add(new AtomicClaim(
                        claim, true, ClaimVerdict.REFUTED,
                        label, strongestRefute.url(), strongestRefute.domain()
                ));
            } else if (strongestConfirm != null) {
                results.add(new AtomicClaim(
                        claim, true, ClaimVerdict.SUPPORTED,
                        "Corroborada por fonte independente em " + strongestConfirm.domain() + ".",
                        strongestConfirm.url(), strongestConfirm.domain()
                ));
            } else {
                ExternalEvidence first = matching.getFirst();
                results.add(new AtomicClaim(
                        claim, true, ClaimVerdict.UNVERIFIED,
                        "Menção relacionada em " + first.domain() + ", porém inconclusiva.",
                        first.url(), first.domain()
                ));
            }
        }
        return List.copyOf(results);
    }

    private static List<ExternalEvidence> findMatchingEvidence(String claim, List<ExternalEvidence> evidence) {
        Set<String> claimTokens = tokens(claim);
        if (claimTokens.isEmpty()) {
            return List.of();
        }
        List<ExternalEvidence> matched = new ArrayList<>();
        for (ExternalEvidence item : evidence) {
            if (item.stance() == EvidenceStance.UNRELATED) {
                continue;
            }
            Set<String> evTokens = tokens(item.title() + " " + item.snippet());
            long shared = claimTokens.stream().filter(evTokens::contains).count();
            double ratio = (double) shared / Math.min(claimTokens.size(), 8);
            if (shared >= 2 || ratio >= 0.25) {
                matched.add(item);
            }
        }
        return matched;
    }

    private static Set<String> tokens(String raw) {
        String norm = SafeText.normalizeForMatching(raw);
        Set<String> out = new HashSet<>();
        for (String part : norm.split("[^a-z0-9]+")) {
            if (part.length() >= 4 && !STOPWORDS.contains(part)) {
                out.add(part);
            }
        }
        return out;
    }
}
