package com.newstrust.domain.model;

/**
 * Posicionamento (stance) de uma evidencia externa ou checagem de fatos em relacao
 * a noticia submetida. Evita o erro classico de RAG ingenuo onde uma checagem que
 * DESMENTE um boato tem alta similaridade textual e acaba inflando o score do boato.
 */
public enum EvidenceStance {
    CONFIRMS,
    CONTRADICTS,
    DEBUNKS,
    UNRELATED,
    INCONCLUSIVE
}
