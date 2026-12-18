package com.newstrust.domain.port.out;

import com.newstrust.domain.model.ExtractedAudioClaim;

public interface AudioClaimExtractorPort {

    ExtractedAudioClaim extractFromAudio(byte[] audioBytes, String mimeType);
}
