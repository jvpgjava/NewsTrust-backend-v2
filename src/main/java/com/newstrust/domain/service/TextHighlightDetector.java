package com.newstrust.domain.service;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.TextHighlight;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Localiza trechos exatos no texto original submetido onde aparecem sinais de
 * manipulacao da teoria da inoculacao (Explainable AI / inline highlights), sem
 * alterar o texto do usuario e sem sobrepor intervalos.
 */
public class TextHighlightDetector {

    private static final List<HighlightRule> RULES = List.of(
            new HighlightRule(
                    "Falsa urgência / corrente viral",
                    "Apela para urgência artificial ou compartilhamento imediato antes de verificar.",
                    Pattern.compile(
                            "(compartilhe antes que (apaguem|deletem)|repasse (para todos|nos grupos|antes que censurem|para \\d+)"
                                    + "|mande (em todos os grupos|para toda sua fam[ií]lia|para seus contatos)"
                                    + "|espalhe essa mensagem|encaminhada com frequ[eê]ncia|alerta m[aá]ximo|aten[cç][aã]o m[aá]xima|\\burgente\\b"
                                    + "|share before they delete|forward to everyone|comparte antes que lo borren|cadena de whatsapp)",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                    )
            ),
            new HighlightRule(
                    "Enquadramento conspiratório",
                    "Sugere ocultação deliberada ou inimigo secreto sem apresentar provas verificáveis.",
                    Pattern.compile(
                            "(a m[ií]dia esconde|grande m[ií]dia omite|verdade que ningu[eé]m conta"
                                    + "|eles n[aã]o querem que voc[eê] saiba|plano secreto|nova ordem mundial"
                                    + "|censurado pela imprensa|m[eé]dicos odeiam|ind[uú]stria farmac[eê]utica esconde|governo oculta"
                                    + "|mainstream media hides|they don'?t want you to know|secret plan|los medios ocultan|la verdad que nadie cuenta)",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                    )
            ),
            new HighlightRule(
                    "Clickbait / promessa milagrosa",
                    "Promete solução milagrosa ou usa gatilho sensacionalista típico de clickbait.",
                    Pattern.compile(
                            "(voc[eê] n[aã]o vai acreditar|o motivo vai te chocar|cura definitiva"
                                    + "|100% comprovad[oa]|receita milagrosa|elimina em \\d+ horas|segredo revelado"
                                    + "|miracle cure|100% proven|cura milagrosa|remedio milagroso)",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                    )
            ),
            new HighlightRule(
                    "Linguagem emocional / alarmista",
                    "Usa adjetivação carregada de medo ou indignação para reduzir o senso crítico.",
                    Pattern.compile(
                            "(\\bchocante\\b|\\bbomba\\b|esc[aâ]ndalo total|\\baterrorizante\\b|\\brevoltante\\b"
                                    + "|destrui[cç][aã]o total|fim do mundo|vergonha nacional|caos total)",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                    )
            ),
            new HighlightRule(
                    "Fonte anônima ou atribuição vaga",
                    "Atribui a informação a fonte não identificável, dificultando a verificação independente.",
                    Pattern.compile(
                            "(um amigo m[eé]dico disse|vazou no whatsapp|recebi no grupo|segundo fontes ocultas"
                                    + "|dizem por a[ií]|fonte secreta confirmou|[aá]udio vazado comprova)",
                            Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
                    )
            ),
            new HighlightRule(
                    "Pontuação apelativa",
                    "Excesso de exclamações ou interrogações usado para amplificar impacto emocional.",
                    Pattern.compile("[!?]{2,}")
            )
    );

    public List<TextHighlight> detect(String content) {
        if (content == null || content.isBlank()) {
            return List.of();
        }
        List<TextHighlight> candidates = new ArrayList<>();
        for (HighlightRule rule : RULES) {
            Matcher matcher = rule.pattern().matcher(content);
            while (matcher.find()) {
                candidates.add(new TextHighlight(
                        matcher.start(),
                        matcher.end(),
                        matcher.group(),
                        rule.category(),
                        rule.explanation()
                ));
            }
        }
        candidates.sort(Comparator.comparingInt(TextHighlight::startIndex)
                .thenComparingInt(h -> -(h.endIndex() - h.startIndex())));

        // Remove sobreposicoes mantendo o match mais longo/prioritario em cada trecho
        List<TextHighlight> nonOverlapping = new ArrayList<>();
        int lastEnd = -1;
        for (TextHighlight h : candidates) {
            if (h.startIndex() >= lastEnd) {
                nonOverlapping.add(h);
                lastEnd = h.endIndex();
                if (nonOverlapping.size() >= 15) {
                    break;
                }
            }
        }
        return List.copyOf(nonOverlapping);
    }

    /** Verifica se uma frase parece opinativa (nao verificavel factualmente). */
    public static boolean isLikelyOpinion(String sentence) {
        String norm = SafeText.normalizeForMatching(sentence);
        return norm.contains("na minha opiniao")
                || norm.contains("acredito que")
                || norm.contains("penso que")
                || norm.contains("ao meu ver")
                || norm.contains("deveria ser");
    }

    private record HighlightRule(String category, String explanation, Pattern pattern) {
    }
}
