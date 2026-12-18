package com.newstrust.domain.model;

import java.util.List;

/**
 * Transcricao, alegacao central e sinais discursivos extraidos de um audio
 * encaminhado (ex.: WhatsApp .ogg / .mp3 / .m4a / .wav).
 */
public record ExtractedAudioClaim(
        String title,
        String transcript,
        List<String> audioSignals
) {

    public ExtractedAudioClaim {
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel identificar o tema principal do audio.");
        }
        if (transcript == null || transcript.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel transcrever fala legivel no audio enviado.");
        }
        audioSignals = audioSignals == null ? List.of() : List.copyOf(audioSignals);
    }
}
