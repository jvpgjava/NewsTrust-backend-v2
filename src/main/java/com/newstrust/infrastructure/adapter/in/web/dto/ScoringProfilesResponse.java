package com.newstrust.infrastructure.adapter.in.web.dto;

import java.util.Map;

public record ScoringProfilesResponse(
        String activeDefault,
        Map<String, ScoreWeightsResponse> profiles
) {
}
