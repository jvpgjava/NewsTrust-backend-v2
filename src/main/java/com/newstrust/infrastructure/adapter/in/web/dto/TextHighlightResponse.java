package com.newstrust.infrastructure.adapter.in.web.dto;

import com.newstrust.domain.model.TextHighlight;

public record TextHighlightResponse(
        int startIndex,
        int endIndex,
        String matchedText,
        String category,
        String explanation
) {

    public static TextHighlightResponse from(TextHighlight h) {
        return new TextHighlightResponse(
                h.startIndex(),
                h.endIndex(),
                h.matchedText(),
                h.category(),
                h.explanation()
        );
    }
}
