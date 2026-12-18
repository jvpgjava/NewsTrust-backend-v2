package com.newstrust.domain.service;

import com.newstrust.domain.model.ScoreWeights;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Registro de perfis de pesos configurados por dominio de aplicacao
 * (ex: default, election, public-health), permitindo selecao dinamica por requisicao
 * sem recompilar o sistema (artigo, Secao 3.2).
 */
public class ScoringProfileRegistry {

    private final String defaultProfileName;
    private final Map<String, ScoreWeights> profiles;

    public ScoringProfileRegistry(String defaultProfileName, Map<String, ScoreWeights> profiles) {
        Map<String, ScoreWeights> copy = new LinkedHashMap<>();
        if (profiles != null) {
            for (Map.Entry<String, ScoreWeights> entry : profiles.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isBlank() && entry.getValue() != null) {
                    copy.put(entry.getKey().trim().toLowerCase(Locale.ROOT), entry.getValue());
                }
            }
        }
        copy.putIfAbsent("default", ScoreWeights.DEFAULT);
        this.profiles = Collections.unmodifiableMap(copy);

        String normalizedDefault = defaultProfileName == null ? "default" : defaultProfileName.trim().toLowerCase(Locale.ROOT);
        this.defaultProfileName = this.profiles.containsKey(normalizedDefault) ? normalizedDefault : "default";
    }

    public static ScoringProfileRegistry defaultOnly(ScoreWeights weights) {
        return new ScoringProfileRegistry("default", Map.of("default", weights == null ? ScoreWeights.DEFAULT : weights));
    }

    public ResolvedProfile resolve(String requestedProfile) {
        if (requestedProfile == null || requestedProfile.isBlank()) {
            return new ResolvedProfile(defaultProfileName, profiles.get(defaultProfileName));
        }
        String key = requestedProfile.trim().toLowerCase(Locale.ROOT);
        ScoreWeights weights = profiles.get(key);
        if (weights == null) {
            throw new IllegalArgumentException(
                    "Perfil de pontuacao desconhecido: '" + requestedProfile + "'. Perfis disponiveis: " + profiles.keySet());
        }
        return new ResolvedProfile(key, weights);
    }

    public String defaultProfileName() {
        return defaultProfileName;
    }

    public Map<String, ScoreWeights> allProfiles() {
        return profiles;
    }

    public record ResolvedProfile(String name, ScoreWeights weights) {
    }
}
