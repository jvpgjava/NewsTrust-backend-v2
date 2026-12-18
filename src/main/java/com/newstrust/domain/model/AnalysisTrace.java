package com.newstrust.domain.model;

/**
 * Trilha estruturada de reprodutibilidade e observabilidade por analise
 * (inspirada no tracing.py do CesucaCode e Secao 4.4 do artigo do NewsTrust):
 * registra perfil de pesos, modelo, temperatura, versao dos prompts e latencias.
 */
public record AnalysisTrace(
        String scoringProfile,
        String modelName,
        double temperature,
        String promptVersion,
        long totalLatencyMs,
        long reputationMs,
        long textMs,
        long verificationMs,
        long explanationMs
) {

    public static final String CURRENT_PROMPT_VERSION = "v2.1";
    public static final AnalysisTrace EMPTY = new AnalysisTrace(
            "default", "unknown", 0.0, CURRENT_PROMPT_VERSION, 0, 0, 0, 0, 0
    );

    public AnalysisTrace {
        scoringProfile = (scoringProfile == null || scoringProfile.isBlank()) ? "default" : scoringProfile;
        modelName = (modelName == null || modelName.isBlank()) ? "unknown" : modelName;
        promptVersion = (promptVersion == null || promptVersion.isBlank()) ? CURRENT_PROMPT_VERSION : promptVersion;
    }
}
