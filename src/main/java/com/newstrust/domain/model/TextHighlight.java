package com.newstrust.domain.model;

import java.util.Objects;

/**
 * Trecho exato destacado dentro do texto submetido (Explainable AI / Inline Highlights)
 * indicando onde ocorreu um sinal de manipulacao ou enquadramento linguistico.
 */
public record TextHighlight(
        int startIndex,
        int endIndex,
        String matchedText,
        String category,
        String explanation
) {

    public TextHighlight {
        if (startIndex < 0 || endIndex <= startIndex) {
            throw new IllegalArgumentException("Intervalo invalido de highlight: [" + startIndex + ", " + endIndex + ")");
        }
        Objects.requireNonNull(matchedText, "matchedText nao pode ser nulo");
        Objects.requireNonNull(category, "category nao pode ser nulo");
        explanation = explanation == null ? "" : explanation;
    }
}
