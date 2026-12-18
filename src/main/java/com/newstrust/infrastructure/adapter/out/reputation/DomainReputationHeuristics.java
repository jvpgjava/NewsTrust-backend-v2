package com.newstrust.infrastructure.adapter.out.reputation;

import com.newstrust.domain.model.SourceReputation;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Heuristica deterministica e sem rede para avaliar sinais estruturais de um dominio
 * quando o ScamAdviser nao esta disponivel ou retorna apenas baseline neutro:
 * - Portais conhecidos de satira/humor (sinalizacao explicita, Secao 4.1 do artigo);
 * - Dominios institucionais oficiais (.gov.br, .edu.br, .jus.br, .leg.br, .who.int, .un.org);
 * - Tentativas de imitacao/typosquatting de veiculos jornalisticos conhecidos;
 * - TLDs frequentemente associados a sites descartaveis/spam e padroes suspeitos de host.
 */
@Component
public class DomainReputationHeuristics {

    private static final double INSTITUTIONAL_SCORE = 85.0;

    private static final Set<String> INSTITUTIONAL_SUFFIXES = Set.of(
            ".gov.br", ".edu.br", ".jus.br", ".leg.br", ".mp.br", ".mil.br",
            ".gov", ".edu", ".who.int", ".un.org", ".unesco.org", ".europa.eu"
    );

    private static final Set<String> HIGH_RISK_TLDS = Set.of(
            ".xyz", ".top", ".click", ".buzz", ".tk", ".ml", ".ga", ".cf",
            ".gq", ".work", ".loan", ".cam", ".icu", ".vip", ".monster"
    );

    private static final Set<String> IMPERSONATED_BRANDS = Set.of(
            "globo", "g1-", "folha", "estadao", "uol-", "cnnbrasil",
            "bbcbrasil", "agenciabrasil", "aosfatos", "reuters", "veja-"
    );

    private static final Set<String> SENSATIONAL_DOMAIN_TOKENS = Set.of(
            "urgente", "bomba", "verdade", "oculto", "alerta", "noticias24",
            "viral", "fakenews", "exclusivo", "revelado", "choque"
    );

    private final CuratedBrazilianOutlets curatedOutlets;

    public DomainReputationHeuristics(CuratedBrazilianOutlets curatedOutlets) {
        this.curatedOutlets = curatedOutlets;
    }

    public SourceReputation evaluate(String domain) {
        if (domain == null || domain.isBlank()) {
            return SourceReputation.neutral("desconhecido");
        }
        String normalized = domain.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("www.")) {
            normalized = normalized.substring(4);
        }

        if (curatedOutlets.isSatireDomain(normalized)) {
            return new SourceReputation(
                    normalized,
                    CuratedBrazilianOutlets.SATIRE_REPUTATION_SCORE,
                    "satira",
                    List.of("Domínio reconhecido como portal de sátira/humor; o conteúdo não deve ser lido como relato factual.")
            );
        }

        if (isInstitutional(normalized)) {
            return new SourceReputation(
                    normalized,
                    INSTITUTIONAL_SCORE,
                    "institucional",
                    List.of("Domínio institucional, acadêmico ou governamental oficial.")
            );
        }

        double score = 50.0;
        List<String> signals = new ArrayList<>();

        if (!curatedOutlets.isTrustedDomain(normalized) && looksLikeBrandImpersonation(normalized)) {
            score -= 30.0;
            signals.add("Suspeita de imitação de veículo jornalístico consolidado no nome do domínio.");
        }

        if (hasHighRiskTld(normalized)) {
            score -= 20.0;
            signals.add("Extensão de domínio (TLD) frequentemente associada a sites efêmeros ou não verificados.");
        }

        long hyphens = normalized.chars().filter(ch -> ch == '-').count();
        if (hyphens >= 3) {
            score -= 10.0;
            signals.add("Domínio com excesso de hífens, padrão comum em sites criados para viralização rápida.");
        }

        for (String token : SENSATIONAL_DOMAIN_TOKENS) {
            if (normalized.contains(token)) {
                score -= 12.0;
                signals.add("Nome do domínio contém termo sensacionalista ('" + token + "').");
                break;
            }
        }

        double clamped = Math.max(5.0, Math.min(100.0, score));
        return new SourceReputation(normalized, clamped, categoryFor(clamped), List.copyOf(signals));
    }

    private static boolean isInstitutional(String domain) {
        for (String suffix : INSTITUTIONAL_SUFFIXES) {
            if (domain.endsWith(suffix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasHighRiskTld(String domain) {
        for (String tld : HIGH_RISK_TLDS) {
            if (domain.endsWith(tld)) {
                return true;
            }
        }
        return false;
    }

    private static boolean looksLikeBrandImpersonation(String domain) {
        int lastDot = domain.lastIndexOf('.');
        String sld = lastDot > 0 ? domain.substring(0, lastDot) : domain;
        for (String brand : IMPERSONATED_BRANDS) {
            if (sld.contains(brand)) {
                return true;
            }
        }
        return false;
    }

    static String categoryFor(double score) {
        if (score >= 80.0) {
            return "confiavel";
        }
        if (score >= 50.0) {
            return "moderada";
        }
        return "suspeita";
    }
}
