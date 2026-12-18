package com.newstrust.infrastructure.adapter.out.text;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.ContentType;
import com.newstrust.domain.model.TextAnalysisReport;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Componente deterministico (sem IA) do fator T, alinhado a teoria da inoculacao
 * psicologica (Roozenbeek et al., Secao 2.1 do artigo) e a distincao entre relato
 * factual, opiniao e satira (Secoes 2.1 e 4.1).
 * <p>
 * Avalia:
 * - Pontuacao excessiva ([!?]{2,}) e uso abusivo de CAIXA ALTA (preservando siglas
 *   jornalisticas reais como IBGE, STF, ANVISA, UNESCO, BNCC, NASA, COVID);
 * - Tecnicas de manipulacao: falsa urgencia/corrente viral, linguagem emocional/alarmista,
 *   enquadramento conspiratorio, clickbait/promessa milagrosa, falsa dicotomia e atribuicao
 *   vaga/anonima;
 * - Descompasso lexico entre titulo e corpo (clickbait disconnect);
 * - Sinais positivos de qualidade jornalistica (atribuicao a fontes nomeadas, citacoes
 *   diretas, dados numericos contextualizados).
 */
@Component
public class HeuristicTextConsistencyAnalyzer {

    private static final Pattern EXCESSIVE_PUNCTUATION = Pattern.compile("[!?]{2,}");
    private static final Pattern UPPERCASE_WORD = Pattern.compile("\\b[A-ZÁÀÂÃÉÈÊÍÏÓÔÕÖÚÇ]{4,}\\b");
    private static final Pattern CONSECUTIVE_CAPS = Pattern.compile("\\b[A-ZÁÀÂÃÉÈÊÍÏÓÔÕÖÚÇ]{3,}\\s+[A-ZÁÀÂÃÉÈÊÍÏÓÔÕÖÚÇ]{3,}\\b");
    private static final Pattern DIRECT_QUOTE = Pattern.compile("[\"“][^\"”]{12,}[\"”]");
    private static final Pattern CONCRETE_DATA = Pattern.compile("\\b(\\d{1,3}([.,]\\d+)?%|R\\$\\s*\\d|\\d{4}|\\d{1,2}\\s+de\\s+(janeiro|fevereiro|marco|abril|maio|junho|julho|agosto|setembro|outubro|novembro|dezembro))\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAMED_ATTRIBUTION = Pattern.compile(
            "\\b(segundo\\s+(o|a|os|as)|de\\s+acordo\\s+com|informou\\s+(o|a)|divulgou\\s+(o|a)|nota\\s+oficial|pesquisa\\s+do|dados\\s+do|relatorio\\s+da|ministerio\\s+da|universidade|instituto"
                    + "|according\\s+to|official\\s+statement|study\\s+by|report\\s+from|ministry\\s+of|university"
                    + "|segun\\s+(el|la|los|las)|de\\s+acuerdo\\s+con|informo\\s+(el|la)|comunicado\\s+oficial|ministerio\\s+de|universidad)\\b",
            Pattern.CASE_INSENSITIVE
    );

    /** Siglas jornalisticas, institucionais e tecnicas legitimas que NAO devem ser penalizadas como caixa alta. */
    private static final Set<String> LEGITIMATE_ACRONYMS = Set.of(
            "IBGE", "STF", "STJ", "TSE", "ONU", "OMS", "SUS", "ANVISA", "INSS", "IPCA",
            "SELIC", "BNCC", "UNESCO", "ENEM", "FGTS", "CNJ", "MPF", "CNPJ", "NASA",
            "COVID", "SARS", "AIDS", "LGBT", "LGBTQ", "BRICS", "MERCOSUL", "OTAN", "NATO",
            "IPEA", "FIOCRUZ", "BUTANTAN", "IBAMA", "INPE", "PNAD", "SISU", "PROUNI",
            "FIES", "BACEN", "COPOM", "BNDES", "PETROBRAS", "ELETROBRAS", "CORREIOS",
            "CESUCA", "UFRGS", "UNICAMP", "UNESP", "UFMG", "UFRJ", "HTML", "HTTP", "HTTPS",
            "JSON", "CNPq", "CAPES", "MEC", "SENAI", "SESI", "SEBRAE", "ABNT", "ANATEL",
            "ANEEL", "ANAC", "DETRAN", "DENATRAN", "PROCON", "LGPD", "MARCO", "CIVIL"
    );

    private static final List<SignalRule> MANIPULATION_RULES = List.of(
            new SignalRule(
                    "Falsa urgência ou apelo à corrente viral",
                    16.0,
                    List.of(
                            "compartilhe antes que apaguem", "compartilhe antes que deletem",
                            "repasse antes que censurem", "repasse para todos", "repasse nos grupos",
                            "mande para toda sua familia", "espalhe essa mensagem", "antes que tirem do ar",
                            "urgente", "alerta maximo", "atencao maxima",
                            "share before they delete", "forward to everyone", "spread the word now",
                            "comparte antes que lo borren", "reenvia a todos", "cadena de whatsapp", "alerta maxima"
                    )
            ),
            new SignalRule(
                    "Linguagem emocional ou alarmista",
                    14.0,
                    List.of(
                            "chocante", "bomba", "escandalo total", "aterrorizante", "revoltante",
                            "destruicao total", "fim do mundo", "vergonha nacional", "caos total",
                            "shocking", "bombshell", "terrifying", "total chaos",
                            "impactante", "escandalo mundial", "aterrador", "caos absoluto"
                    )
            ),
            new SignalRule(
                    "Enquadramento conspiratório ou inimigo oculto",
                    18.0,
                    List.of(
                            "midia esconde", "grande midia omite", "verdade que ninguem conta",
                            "eles nao querem que voce saiba", "plano secreto", "nova ordem mundial",
                            "censurado pela imprensa", "medicos odeiam", "industria farmaceutica esconde",
                            "governo oculta", "they dont want you to know", "mainstream media hides",
                            "secret plan", "doctors hate this", "big pharma hides",
                            "los medios ocultan", "la verdad que nadie cuenta", "no quieren que sepas", "plan secreto"
                    )
            ),
            new SignalRule(
                    "Clickbait ou promessa milagrosa sem evidência",
                    16.0,
                    List.of(
                            "voce nao vai acreditar", "o motivo vai te chocar", "cura definitiva",
                            "100% comprovado", "receita milagrosa", "elimina em 24 horas",
                            "segredo revelado", "truque secreto", "you wont believe", "miracle cure",
                            "100% proven", "cura milagrosa", "no vas a creer", "remedio milagroso"
                    )
            ),
            new SignalRule(
                    "Falsa dicotomia ou generalização extrema",
                    10.0,
                    List.of(
                            "ou voce acorda ou", "so existem dois lados", "todo mundo sabe que",
                            "todos os politicos sao", "ninguem tem coragem de dizer", "acorde povo",
                            "wake up people", "everyone knows that", "despierta pueblo", "todos los politicos son"
                    )
            ),
            new SignalRule(
                    "Atribuição vaga ou fonte anônima inverificável",
                    12.0,
                    List.of(
                            "um amigo medico disse", "vazou no whatsapp", "recebi no grupo",
                            "segundo fontes ocultas", "dizem por ai", "fonte secreta confirmou",
                            "ouvi dizer que", "audio vazado comprova",
                            "leaked audio proves", "secret source confirmed", "a doctor friend told me",
                            "audio filtrado confirma", "fuentes ocultas", "un amigo medico dijo"
                    )
            )
    );

    private static final List<String> SATIRE_MARKERS = List.of(
            "sensacionalista", "noticia ficticia", "texto satirico", "humor politico",
            "ironia", "sarcasmo", "parodia", "the onion", "babylon bee", "el mundo today", "satira"
    );

    private static final List<String> OPINION_MARKERS = List.of(
            "na minha opiniao", "ao meu ver", "acredito que", "artigo de opiniao",
            "editorial", "coluna de opiniao", "penso que", "defendo que",
            "in my opinion", "opinion piece", "i believe that",
            "en mi opinion", "articulo de opinion", "creo que"
    );

    private static final Set<String> STOPWORDS = Set.of(
            "para", "como", "sobre", "entre", "apos", "antes", "ainda", "pelo", "pela",
            "pelos", "pelas", "com", "sem", "mais", "menos", "muito", "esta", "este",
            "isso", "esse", "essa", "aqui", "onde", "quando", "porque", "por", "que",
            "uma", "uns", "umas", "dos", "das", "nos", "nas", "foi", "sao", "ser",
            "the", "and", "for", "with", "that", "this", "from", "are", "was", "have"
    );

    private static final double PUNCTUATION_PENALTY = 8.0;
    private static final double ALL_CAPS_PENALTY = 5.0;
    private static final double CONSECUTIVE_CAPS_PENALTY = 8.0;
    private static final double HEADLINE_DISCONNECT_PENALTY = 10.0;

    public double analyze(String title, String content) {
        return analyzeDetailed(title, content).score();
    }

    public TextAnalysisReport analyzeDetailed(String title, String content) {
        String safeTitle = title == null ? "" : title;
        String safeContent = content == null ? "" : content;
        String combined = safeTitle + " " + safeContent;
        String normalized = SafeText.normalizeForMatching(combined);

        double score = 100.0;
        Set<String> manipulationSignals = new LinkedHashSet<>();
        List<String> qualitySignals = new ArrayList<>();
        List<String> inconsistencies = new ArrayList<>();

        int punctuationHits = countMatches(EXCESSIVE_PUNCTUATION, combined);
        if (punctuationHits > 0) {
            score -= Math.min(24.0, PUNCTUATION_PENALTY * punctuationHits);
            manipulationSignals.add("Pontuação excessiva ou apelativa (" + punctuationHits + " ocorrência(s))");
        }

        int shoutingWords = countNonAcronymCaps(combined);
        if (shoutingWords > 0) {
            score -= Math.min(25.0, ALL_CAPS_PENALTY * shoutingWords);
            manipulationSignals.add("Uso enfatizado de CAIXA ALTA fora de siglas (" + shoutingWords + " termo(s))");
        }
        int capsPhrases = countConsecutiveCapsPhrases(combined);
        if (capsPhrases > 0) {
            score -= Math.min(16.0, CONSECUTIVE_CAPS_PENALTY * capsPhrases);
        }

        int ruleHits = 0;
        for (SignalRule rule : MANIPULATION_RULES) {
            int matches = countRuleMatches(normalized, rule.terms());
            if (matches > 0) {
                ruleHits++;
                // Primeiro hit aplica penalidade cheia; hits extras na mesma categoria adicionam metade
                score -= rule.penalty() + (matches - 1) * (rule.penalty() * 0.4);
                manipulationSignals.add(rule.label());
            }
        }

        // Verifica desconexao severa entre titulo e corpo (clickbait) quando ha corpo substantivo
        if (hasHeadlineBodyDisconnect(safeTitle, safeContent)) {
            score -= HEADLINE_DISCONNECT_PENALTY;
            inconsistencies.add("Baixa correspondência lexical entre o título e o corpo do texto (possível título sensacionalista/clickbait).");
        }

        // Sinais positivos de qualidade jornalistica (nao mascaram desinformacao forte, mas protegem reportagens reais)
        boolean hasAttribution = NAMED_ATTRIBUTION.matcher(normalized).find();
        boolean hasQuotes = DIRECT_QUOTE.matcher(safeContent).find();
        boolean hasConcreteData = CONCRETE_DATA.matcher(normalized).find();

        if (hasAttribution) {
            qualitySignals.add("Atribuição explícita a fontes, instituições ou documentos.");
        }
        if (hasQuotes) {
            qualitySignals.add("Presença de citações diretas.");
        }
        if (hasConcreteData) {
            qualitySignals.add("Dados concretos (datas, percentuais ou valores contextualizados).");
        }

        if (ruleHits == 0 && punctuationHits == 0 && shoutingWords == 0) {
            // Texto limpo permanece em 100
            score = Math.min(100.0, score);
        } else if (ruleHits <= 1 && (hasAttribution || hasQuotes)) {
            // Pequena amortizacao quando ha apenas um termo ambiguo em reportagem com fontes nomeadas
            score = Math.min(95.0, score + 5.0);
        }

        ContentType contentType = classifyContentType(normalized, ruleHits, manipulationSignals.size(), hasAttribution);
        double clamped = Math.max(0.0, Math.min(100.0, score));

        return new TextAnalysisReport(
                clamped,
                contentType,
                List.copyOf(manipulationSignals),
                List.copyOf(qualitySignals),
                List.copyOf(inconsistencies)
        );
    }

    private static ContentType classifyContentType(String normalized, int ruleHits, int totalSignals, boolean hasAttribution) {
        for (String marker : SATIRE_MARKERS) {
            if (normalized.contains(marker)) {
                return ContentType.SATIRE;
            }
        }
        if (ruleHits >= 2 || totalSignals >= 3) {
            return ContentType.SENSATIONALIST;
        }
        for (String marker : OPINION_MARKERS) {
            if (normalized.contains(marker)) {
                return ContentType.OPINION;
            }
        }
        if (hasAttribution || normalized.length() >= 80) {
            return ContentType.FACTUAL_CLAIM;
        }
        return ContentType.UNCLEAR;
    }

    private static int countNonAcronymCaps(String text) {
        Matcher matcher = UPPERCASE_WORD.matcher(text);
        int count = 0;
        while (matcher.find()) {
            String word = matcher.group();
            if (!LEGITIMATE_ACRONYMS.contains(word)) {
                count++;
            }
        }
        return count;
    }

    private static int countConsecutiveCapsPhrases(String text) {
        Matcher matcher = CONSECUTIVE_CAPS.matcher(text);
        int count = 0;
        while (matcher.find()) {
            String[] parts = matcher.group().split("\\s+");
            boolean allAcronyms = true;
            for (String part : parts) {
                if (!LEGITIMATE_ACRONYMS.contains(part)) {
                    allAcronyms = false;
                    break;
                }
            }
            if (!allAcronyms) {
                count++;
            }
        }
        return count;
    }

    private static boolean hasHeadlineBodyDisconnect(String title, String content) {
        Set<String> titleTokens = significantTokens(title);
        Set<String> contentTokens = significantTokens(content);
        if (titleTokens.size() < 3 || contentTokens.size() < 12) {
            return false;
        }
        long overlap = titleTokens.stream().filter(contentTokens::contains).count();
        return overlap == 0;
    }

    private static Set<String> significantTokens(String raw) {
        String normalized = SafeText.normalizeForMatching(raw);
        String[] words = normalized.split("[^a-z0-9]+");
        Set<String> tokens = new HashSet<>();
        for (String word : words) {
            if (word.length() >= 4 && !STOPWORDS.contains(word)) {
                tokens.add(word);
            }
        }
        return tokens;
    }

    private static int countMatches(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }

    private static int countRuleMatches(String normalizedText, List<String> terms) {
        int count = 0;
        for (String term : terms) {
            if (normalizedText.contains(term)) {
                count++;
            }
        }
        return count;
    }

    private record SignalRule(String label, double penalty, List<String> terms) {
    }
}
