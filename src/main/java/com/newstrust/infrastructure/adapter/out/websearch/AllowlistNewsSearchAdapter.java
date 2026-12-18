package com.newstrust.infrastructure.adapter.out.websearch;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import com.newstrust.domain.port.out.ExternalVerificationPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter de verificacao cruzada externa em allowlist de veiculos jornalisticos e
 * agencias de checagem (inspirado no AllowlistWebSearchAdapter do MalhaAI e no
 * web_search.py do CesucaCode).
 * <p>
 * Seguranca e confiabilidade:
 * - Consulta apenas o endpoint HTTPS do DuckDuckGo HTML sem seguir redirecionamentos;
 * - Aceita exclusivamente URLs HTTPS cujos dominios pertenca a allowlist curada;
 * - Sanitiza e trunca todos os trechos recuperados (tratados como DADOS, nunca ordens);
 * - Classifica o stance (DEBUNKS, CONTRADICTS, CONFIRMS, INCONCLUSIVE, UNRELATED) com
 *   regras deterministicas de checagem + sobreposicao lexica com a noticia submetida;
 * - Qualquer falha de rede ou timeout degrada graciosamente para lista vazia.
 */
@Component
public class AllowlistNewsSearchAdapter implements ExternalVerificationPort {

    private static final Logger log = LoggerFactory.getLogger(AllowlistNewsSearchAdapter.class);

    static final Set<String> FACT_CHECKING_DOMAINS = Set.of(
            "aosfatos.org",
            "lupa.uol.com.br",
            "boatos.org",
            "e-farsas.com",
            "projetocomprova.com.br",
            "checamos.afp.com",
            "snopes.com",
            "politifact.com",
            "factcheck.org",
            "fullfact.org",
            "maldita.es",
            "chequeado.com",
            "newtral.es",
            "poligrafo.sapo.pt"
    );

    static final Set<String> TRUSTED_NEWS_DOMAINS = Set.of(
            "g1.globo.com",
            "oglobo.globo.com",
            "valor.globo.com",
            "folha.uol.com.br",
            "estadao.com.br",
            "agenciabrasil.ebc.com.br",
            "bbc.com",
            "cnnbrasil.com.br",
            "uol.com.br",
            "poder360.com.br",
            "nexojornal.com.br",
            "reuters.com",
            "apnews.com",
            "dw.com"
    );

    private static final List<String> DEBUNK_MARKERS = List.of(
            "e falso", "falso que", "fake news", "e fake", "boato", "mentira",
            "enganoso", "distorcido", "nao e verdade", "desmentido", "desmente",
            "farsa", "fora de contexto", "checamos", "fato ou fake",
            "false claim", "pants on fire", "hoax", "debunked", "misleading", "not true",
            "es falso", "bulo", "enganoso", "desinformacion", "sin pruebas"
    );

    private static final List<String> CONFIRM_FACTCHECK_MARKERS = List.of(
            "e verdade", "verdadeiro", "e fato", "confirmado", "procede", "mostly true", "rated true"
    );

    private static final Set<String> STOPWORDS = Set.of(
            "para", "como", "sobre", "entre", "apos", "antes", "ainda", "pelo", "pela",
            "pelos", "pelas", "com", "sem", "mais", "menos", "muito", "esta", "este",
            "isso", "esse", "essa", "aqui", "onde", "quando", "porque", "que", "uma",
            "dos", "das", "nos", "nas", "foi", "sao", "ser", "falso", "fake", "noticia",
            "urgente", "bomba", "the", "and", "for", "with", "that", "this", "from", "are", "was"
    );

    private static final Pattern HREF = Pattern.compile("uddg=([^&\"]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TITLE = Pattern.compile(
            "class=\"result__a\"[^>]*>(.*?)</a>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final Pattern SNIPPET = Pattern.compile(
            "class=\"result__snippet\"[^>]*>(.*?)</", Pattern.CASE_INSENSITIVE | Pattern.DOTALL
    );
    private static final URI SEARCH_ENDPOINT = URI.create("https://html.duckduckgo.com/html/");

    private final boolean enabled;
    private final int timeoutSeconds;
    private volatile HttpClient http;

    public AllowlistNewsSearchAdapter(
            @Value("${newstrust.verification.web-search.enabled:true}") boolean enabled,
            @Value("${newstrust.verification.web-search.timeout-seconds:6}") int timeoutSeconds
    ) {
        this.enabled = enabled;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
    }

    @Override
    public List<ExternalEvidence> searchEvidence(String title, String content, int maxResults) {
        if (!enabled || maxResults <= 0 || title == null || title.isBlank()) {
            return List.of();
        }

        String claimQuery = buildClaimQuery(title, content);
        if (claimQuery.isBlank()) {
            return List.of();
        }

        Map<String, ExternalEvidence> mergedByUrl = new LinkedHashMap<>();

        // 1) Consulta priorizada em agencias de checagem (detecta boatos ja desmentidos)
        String factCheckSites = "site:aosfatos.org OR site:lupa.uol.com.br OR site:boatos.org OR site:e-farsas.com "
                + "OR site:projetocomprova.com.br OR site:checamos.afp.com OR site:snopes.com OR site:politifact.com";
        for (RawHit hit : executeSearch(claimQuery + " (" + factCheckSites + ")", maxResults)) {
            ExternalEvidence evidence = classifyHit(title, content, hit);
            if (evidence != null) {
                mergedByUrl.putIfAbsent(evidence.url(), evidence);
            }
        }

        // 2) Consulta em veiculos jornalisticos consolidados (corroboracao independente ou Fato ou Fake)
        if (mergedByUrl.size() < maxResults) {
            String newsSites = "site:g1.globo.com OR site:folha.uol.com.br OR site:estadao.com.br "
                    + "OR site:agenciabrasil.ebc.com.br OR site:bbc.com OR site:reuters.com OR site:apnews.com";
            for (RawHit hit : executeSearch(claimQuery + " (" + newsSites + ")", maxResults)) {
                ExternalEvidence evidence = classifyHit(title, content, hit);
                if (evidence != null) {
                    mergedByUrl.putIfAbsent(evidence.url(), evidence);
                    if (mergedByUrl.size() >= maxResults) {
                        break;
                    }
                }
            }
        }

        return mergedByUrl.values().stream().limit(maxResults).toList();
    }

    /**
     * Pura e deterministica: classifica um resultado de busca contra a noticia submetida.
     */
    static ExternalEvidence classifyHit(String submittedTitle, String submittedContent, RawHit hit) {
        if (hit == null || hit.url() == null || !isAllowlistedUrl(hit.url())) {
            return null;
        }
        String domain = extractHost(hit.url());
        if (domain == null) {
            return null;
        }

        boolean isFactChecker = isFactCheckingSource(domain, hit.url());
        String cleanTitle = SafeText.sanitizeForLlm(hit.title(), 200);
        String cleanSnippet = SafeText.sanitizeForLlm(hit.snippet(), 380);
        if (cleanTitle.isBlank() && cleanSnippet.isBlank()) {
            return null;
        }

        double overlap = tokenOverlap(submittedTitle + " " + truncate(submittedContent, 300), cleanTitle + " " + cleanSnippet);
        if (overlap < 0.15) {
            return new ExternalEvidence(cleanTitle, hit.url(), domain, cleanSnippet, isFactChecker, EvidenceStance.UNRELATED);
        }

        String normalizedHit = SafeText.normalizeForMatching(cleanTitle + " " + cleanSnippet);
        boolean hasDebunkMarker = containsAny(normalizedHit, DEBUNK_MARKERS);
        boolean hasConfirmFactCheckMarker = containsAny(normalizedHit, CONFIRM_FACTCHECK_MARKERS);

        EvidenceStance stance;
        if (isFactChecker) {
            if (hasDebunkMarker && !hasConfirmFactCheckMarker) {
                stance = EvidenceStance.DEBUNKS;
            } else if (hasConfirmFactCheckMarker && !hasDebunkMarker) {
                stance = EvidenceStance.CONFIRMS;
            } else if (hasDebunkMarker) {
                // Em manchetes do tipo "Fato ou Fake: e falso que...", prevalece o desmentido
                stance = EvidenceStance.DEBUNKS;
            } else {
                stance = EvidenceStance.INCONCLUSIVE;
            }
        } else {
            if (hasDebunkMarker) {
                stance = EvidenceStance.CONTRADICTS;
            } else if (overlap >= 0.28) {
                stance = EvidenceStance.CONFIRMS;
            } else {
                stance = EvidenceStance.INCONCLUSIVE;
            }
        }

        return new ExternalEvidence(cleanTitle, hit.url(), domain, cleanSnippet, isFactChecker, stance);
    }

    static String buildClaimQuery(String title, String content) {
        String cleanTitle = SafeText.sanitizeForLlm(title, 160)
                .replaceAll("[\"'<>(){}\\[\\]]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (cleanTitle.length() >= 30) {
            return cleanTitle;
        }
        String extra = SafeText.sanitizeForLlm(content, 120)
                .replaceAll("[\"'<>(){}\\[\\]]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return (cleanTitle + " " + extra).trim();
    }

    private List<RawHit> executeSearch(String query, int limit) {
        try {
            URI url = URI.create(SEARCH_ENDPOINT + "?q=" + URLEncoder.encode(query, StandardCharsets.UTF_8));
            if (!"https".equalsIgnoreCase(url.getScheme()) || !"html.duckduckgo.com".equalsIgnoreCase(url.getHost())) {
                return List.of();
            }

            HttpRequest request = HttpRequest.newBuilder(url)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("User-Agent", "NewsTrust/2.0 (media-literacy-verification; educational)")
                    .GET()
                    .build();

            HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                log.debug("Busca externa de verificacao retornou HTTP {}", response.statusCode());
                return List.of();
            }
            return parseHtml(response.body(), limit);
        } catch (Exception e) {
            log.debug("Verificacao cruzada externa indisponivel: {}", e.getMessage());
            return List.of();
        }
    }

    static List<RawHit> parseHtml(String html, int limit) {
        if (html == null || html.isBlank()) {
            return List.of();
        }
        List<String> urls = new ArrayList<>();
        Matcher hrefs = HREF.matcher(html);
        while (hrefs.find()) {
            String decoded = decode(hrefs.group(1));
            if (decoded != null && isAllowlistedUrl(decoded)) {
                urls.add(decoded);
            }
        }
        List<String> titles = new ArrayList<>();
        Matcher titleMatcher = TITLE.matcher(html);
        while (titleMatcher.find()) {
            titles.add(stripHtml(titleMatcher.group(1)));
        }
        List<String> snippets = new ArrayList<>();
        Matcher snippetMatcher = SNIPPET.matcher(html);
        while (snippetMatcher.find()) {
            snippets.add(stripHtml(snippetMatcher.group(1)));
        }

        List<RawHit> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int total = Math.min(limit, urls.size());
        for (int i = 0; i < total; i++) {
            String url = urls.get(i);
            if (!seen.add(url)) {
                continue;
            }
            String title = i < titles.size() && !titles.get(i).isBlank() ? titles.get(i) : url;
            String snippet = i < snippets.size() ? snippets.get(i) : "";
            out.add(new RawHit(title, url, snippet));
        }
        return out;
    }

    static boolean isAllowlistedUrl(String url) {
        String host = extractHost(url);
        if (host == null) {
            return false;
        }
        return matchesDomainSet(host, FACT_CHECKING_DOMAINS) || matchesDomainSet(host, TRUSTED_NEWS_DOMAINS);
    }

    private static boolean isFactCheckingSource(String host, String url) {
        if (matchesDomainSet(host, FACT_CHECKING_DOMAINS)) {
            return true;
        }
        String lowerUrl = url.toLowerCase(Locale.ROOT);
        return lowerUrl.contains("/fato-ou-fake/")
                || lowerUrl.contains("/estadao-verifica/")
                || lowerUrl.contains("/checagem/")
                || lowerUrl.contains("/fact-check/");
    }

    private static boolean matchesDomainSet(String host, Set<String> allowlist) {
        for (String allowed : allowlist) {
            if (host.equals(allowed) || host.endsWith("." + allowed)) {
                return true;
            }
        }
        return false;
    }

    private static String extractHost(String url) {
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null) {
                return null;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (Exception e) {
            return null;
        }
    }

    private static double tokenOverlap(String claim, String candidate) {
        Set<String> claimTokens = significantTokens(claim);
        Set<String> candidateTokens = significantTokens(candidate);
        if (claimTokens.isEmpty() || candidateTokens.isEmpty()) {
            return 0.0;
        }
        long shared = claimTokens.stream().filter(candidateTokens::contains).count();
        return (double) shared / Math.min(claimTokens.size(), 10);
    }

    private static Set<String> significantTokens(String raw) {
        String normalized = SafeText.normalizeForMatching(raw);
        String[] parts = normalized.split("[^a-z0-9]+");
        Set<String> tokens = new HashSet<>();
        for (String part : parts) {
            if (part.length() >= 4 && !STOPWORDS.contains(part)) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private static boolean containsAny(String normalized, List<String> markers) {
        for (String marker : markers) {
            if (normalized.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    private HttpClient client() {
        HttpClient local = this.http;
        if (local == null) {
            synchronized (this) {
                if (this.http == null) {
                    this.http = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(Math.min(5, timeoutSeconds)))
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .build();
                }
                local = this.http;
            }
        }
        return local;
    }

    private static String decode(String raw) {
        try {
            return URLDecoder.decode(raw, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
    }

    private static String stripHtml(String raw) {
        return raw.replaceAll("(?s)<[^>]*>", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#x27;", "'")
                .replace("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max);
    }

    record RawHit(String title, String url, String snippet) {
    }
}
