package com.newstrust.infrastructure.adapter.out.dissemination;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.NewsContentSubmission;
import com.newstrust.domain.port.out.DisseminationPatternPort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.OptionalDouble;

/**
 * Analisa sinais explicitos de disseminacao viral/corrente no conteudo (padroes
 * tipicos de encaminhamento em massa em mensageiros como WhatsApp/Telegram).
 * <p>
 * Quando nao ha sinais concretos de propagacao coordenada/corrente, retorna
 * {@link OptionalDouble#empty()} para que o dominio aplique o baseline neutro (50/100)
 * de forma transparente, exatamente como especificado na Secao 3.2 do artigo.
 */
@Component
public class NoOpDisseminationPatternProvider implements DisseminationPatternPort {

    private static final List<String> VIRAL_CHAIN_MARKERS = List.of(
            "encaminhada com frequencia",
            "repasse para todos",
            "repasse nos grupos",
            "repasse para 10",
            "repasse para 5",
            "mande em todos os grupos",
            "mande para seus contatos",
            "mande para toda sua familia",
            "compartilhe antes que apaguem",
            "compartilhe antes que deletem",
            "compartilhe com seus amigos",
            "espalhe essa mensagem",
            "viralize antes que censurem",
            "forward this to everyone",
            "share before they delete"
    );

    @Override
    public OptionalDouble analyze(NewsContentSubmission submission) {
        if (submission == null) {
            return OptionalDouble.empty();
        }
        String normalized = SafeText.normalizeForMatching(submission.title() + " " + submission.content());
        int hits = 0;
        for (String marker : VIRAL_CHAIN_MARKERS) {
            if (normalized.contains(marker)) {
                hits++;
            }
        }
        if (hits == 0) {
            return OptionalDouble.empty();
        }
        return hits >= 2 ? OptionalDouble.of(15.0) : OptionalDouble.of(32.0);
    }
}
