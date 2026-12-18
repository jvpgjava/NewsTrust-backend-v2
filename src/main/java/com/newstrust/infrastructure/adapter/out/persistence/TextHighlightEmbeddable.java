package com.newstrust.infrastructure.adapter.out.persistence;

import com.newstrust.domain.model.TextHighlight;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class TextHighlightEmbeddable {

    @Column(name = "start_index", nullable = false)
    private int startIndex;

    @Column(name = "end_index", nullable = false)
    private int endIndex;

    @Column(name = "matched_text", nullable = false, columnDefinition = "TEXT")
    private String matchedText;

    @Column(name = "category", nullable = false, length = 120)
    private String category;

    @Column(name = "explanation", nullable = false, columnDefinition = "TEXT")
    private String explanation;

    protected TextHighlightEmbeddable() {
        // JPA
    }

    public static TextHighlightEmbeddable fromDomain(TextHighlight h) {
        TextHighlightEmbeddable e = new TextHighlightEmbeddable();
        e.startIndex = h.startIndex();
        e.endIndex = h.endIndex();
        e.matchedText = h.matchedText();
        e.category = h.category();
        e.explanation = h.explanation();
        return e;
    }

    public TextHighlight toDomain() {
        return new TextHighlight(startIndex, endIndex, matchedText, category, explanation);
    }
}
