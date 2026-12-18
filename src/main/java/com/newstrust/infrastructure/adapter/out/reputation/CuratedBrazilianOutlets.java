package com.newstrust.infrastructure.adapter.out.reputation;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.Set;

/**
 * Lista curada de veiculos jornalisticos brasileiros e internacionais com registro
 * editorial publico consolidado (artigo, Secao 3.2), alem de agencias de checagem e
 * registro de portais de satira (Secao 4.1). Suporta matching exato e por subdominio
 * (ex: {@code economia.estadao.com.br} reconhece {@code estadao.com.br}).
 */
@Component
public class CuratedBrazilianOutlets {

    /** Reputacao atribuida a qualquer dominio presente na lista curada - "confiavel" por definicao. */
    public static final double CURATED_REPUTATION_SCORE = 90.0;

    /** Reputacao atribuida a portais reconhecidos de satira/humor (nao sao jornalismo factual). */
    public static final double SATIRE_REPUTATION_SCORE = 25.0;

    private static final String RESOURCE_PATH = "reputation/curated-brazilian-outlets.txt";
    private static final String SATIRE_RESOURCE_PATH = "reputation/satire-domains.txt";

    private final Set<String> domains;
    private final Set<String> satireDomains;

    public CuratedBrazilianOutlets() {
        this.domains = loadDomains(RESOURCE_PATH);
        this.satireDomains = loadDomains(SATIRE_RESOURCE_PATH);
    }

    public OptionalDouble reputationFor(String domain) {
        if (domain == null || domain.isBlank()) {
            return OptionalDouble.empty();
        }
        String normalized = normalizeDomain(domain);
        if (matchesAny(normalized, satireDomains)) {
            return OptionalDouble.empty();
        }
        return matchesAny(normalized, domains)
                ? OptionalDouble.of(CURATED_REPUTATION_SCORE)
                : OptionalDouble.empty();
    }

    public boolean isSatireDomain(String domain) {
        if (domain == null || domain.isBlank()) {
            return false;
        }
        return matchesAny(normalizeDomain(domain), satireDomains);
    }

    public boolean isTrustedDomain(String domain) {
        return reputationFor(domain).isPresent();
    }

    private static boolean matchesAny(String normalizedDomain, Set<String> registry) {
        if (registry.contains(normalizedDomain)) {
            return true;
        }
        int dot = normalizedDomain.indexOf('.');
        while (dot > 0 && dot < normalizedDomain.length() - 1) {
            String parent = normalizedDomain.substring(dot + 1);
            if (registry.contains(parent)) {
                return true;
            }
            dot = normalizedDomain.indexOf('.', dot + 1);
        }
        return false;
    }

    private static String normalizeDomain(String domain) {
        String lower = domain.trim().toLowerCase(Locale.ROOT);
        return lower.startsWith("www.") ? lower.substring(4) : lower;
    }

    private static Set<String> loadDomains(String resourcePath) {
        Set<String> result = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                new ClassPathResource(resourcePath).getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }
                result.add(trimmed.toLowerCase(Locale.ROOT));
            }
        } catch (IOException e) {
            throw new IllegalStateException("Nao foi possivel carregar " + resourcePath, e);
        }
        return Set.copyOf(result);
    }
}
