package com.newstrust.domain.model;

/**
 * Classificacao editorial/discursiva do texto analisado, alinhada a Secao 2.1
 * (distincao de Hannah Arendt entre verdade factual e opiniao) e Secao 4.1
 * (sinalizacao explicita de textos satiricos) do artigo do NewsTrust.
 */
public enum ContentType {
    FACTUAL_CLAIM,
    OPINION,
    SATIRE,
    SENSATIONALIST,
    UNCLEAR
}
