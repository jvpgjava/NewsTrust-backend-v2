package com.newstrust.infrastructure.adapter.out.websearch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.EvidenceStance;
import com.newstrust.domain.model.ExternalEvidence;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Integracao com a Google Fact Check Tools API (ClaimReview estruturado de agencias
 * como Lupa, Aos Fatos, Comprova, Estadao Verifica, G1 Fato ou Fake, AFP Checamos,
 * PolitiFact e Snopes).
 * <p>
 * Quando a chave {@code newstrust.verification.factcheck.api-key} nao esta configurada,
 * retorna lista vazia silenciosamente e o pipeline prossegue com a busca em allowlist.
 */
@Component
public class GoogleFactCheckAdapter {

    private static final Logger log = LoggerFactory.getLogger(GoogleFactCheckAdapter.class);
    private static final String DEFAULT_BASE_URL = "https://factchecktools.googleapis.com/v1alpha1/claims:search";

    private static final List<String> FALSE_RATINGS = List.of(
            "falso", "fake", "mentira", "boato", "enganoso", "distorcido", "farsa",
            "exagerado", "sem provas", "fora de contexto", "nao e verdade", "desmentido",
            "false", "pants on fire", "hoax", "misleading", "mostly false", "fabricated", "scam"
    );

    private static final List<String> TRUE_RATINGS = List.of(
            "verdadeiro", "e fato", "fato", "procede", "verdade", "correto",
            "true", "mostly true", "accurate", "confirmed"
    );

    private static final List<String> MIXED_RATINGS = List.of(
            "parcialmente", "impreciso", "meia verdade", "subestimado", "insustentavel",
            "half true", "mixture", "mixed", "unproven", "partly"
    );

    private final String apiKey;
    private final String baseUrl;
    private final int timeoutSeconds;
    private final ObjectMapper objectMapper;
    private volatile HttpClient http;

    public GoogleFactCheckAdapter(
            @Value("${newstrust.verification.factcheck.api-key:}") String apiKey,
            @Value("${newstrust.verification.factcheck.base-url:" + DEFAULT_BASE_URL + "}") String baseUrl,
            @Value("${newstrust.verification.factcheck.timeout-seconds:6}") int timeoutSeconds,
            ObjectMapper objectMapper
    ) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.baseUrl = baseUrl;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
        this.objectMapper = objectMapper;
    }

    public List<ExternalEvidence> search(String title, String content, int maxResults) {
        if (apiKey.isBlank() || maxResults <= 0 || title == null || title.isBlank()) {
            return List.of();
        }
        String query = AllowlistNewsSearchAdapter.buildClaimQuery(title, content);
        if (query.isBlank()) {
            return List.of();
        }

        try {
            URI uri = URI.create(baseUrl
                    + "?query=" + URLEncoder.encode(query, StandardCharsets.UTF_8)
                    + "&pageSize=" + Math.min(10, maxResults)
                    + "&key=" + URLEncoder.encode(apiKey, StandardCharsets.UTF_8));

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Accept", "application/json")
                    .GET()
                    .build();

            HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 400) {
                log.debug("Google Fact Check Tools API retornou HTTP {}", response.statusCode());
                return List.of();
            }
            return parseResponse(response.body(), maxResults);
        } catch (Exception e) {
            log.debug("Google Fact Check Tools API indisponivel: {}", e.getMessage());
            return List.of();
        }
    }

    List<ExternalEvidence> parseResponse(String json, int maxResults) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode claims = root.get("claims");
            if (claims == null || !claims.isArray()) {
                return List.of();
            }

            Map<String, ExternalEvidence> byUrl = new LinkedHashMap<>();
            for (JsonNode claim : claims) {
                String claimText = SafeText.sanitizeForLlm(text(claim, "text"), 220);
                JsonNode reviews = claim.get("claimReview");
                if (reviews == null || !reviews.isArray()) {
                    continue;
                }
                for (JsonNode review : reviews) {
                    String url = text(review, "url");
                    if (url == null || !url.toLowerCase(Locale.ROOT).startsWith("https://")) {
                        continue;
                    }
                    String publisherSite = extractDomain(url, review.get("publisher"));
                    if (publisherSite == null) {
                        continue;
                    }
                    String rating = text(review, "textualRating");
                    EvidenceStance stance = mapTextualRating(rating);
                    String reviewTitle = SafeText.sanitizeForLlm(text(review, "title"), 200);
                    if (reviewTitle.isBlank()) {
                        reviewTitle = claimText.isBlank() ? publisherSite : claimText;
                    }
                    String snippet = buildSnippet(rating, claimText);
                    byUrl.putIfAbsent(url, new ExternalEvidence(
                            reviewTitle, url, publisherSite, snippet, true, stance));
                    if (byUrl.size() >= maxResults) {
                        return new ArrayList<>(byUrl.values());
                    }
                }
            }
            return new ArrayList<>(byUrl.values());
        } catch (Exception e) {
            log.debug("Falha ao interpretar resposta do Google Fact Check API: {}", e.getMessage());
            return List.of();
        }
    }

    static EvidenceStance mapTextualRating(String textualRating) {
        if (textualRating == null || textualRating.isBlank()) {
            return EvidenceStance.INCONCLUSIVE;
        }
        String normalized = SafeText.normalizeForMatching(textualRating);
        for (String marker : MIXED_RATINGS) {
            if (normalized.contains(marker)) {
                return EvidenceStance.INCONCLUSIVE;
            }
        }
        for (String marker : FALSE_RATINGS) {
            if (normalized.contains(marker)) {
                return EvidenceStance.DEBUNKS;
            }
        }
        for (String marker : TRUE_RATINGS) {
            if (normalized.contains(marker)) {
                return EvidenceStance.CONFIRMS;
            }
        }
        return EvidenceStance.INCONCLUSIVE;
    }

    private static String buildSnippet(String rating, String claimText) {
        StringBuilder sb = new StringBuilder();
        if (rating != null && !rating.isBlank()) {
            sb.append("Classificação oficial: ").append(SafeText.sanitizeForLlm(rating, 80)).append(". ");
        }
        if (!claimText.isBlank()) {
            sb.append("Alegação checada: ").append(claimText);
        }
        return sb.toString().trim();
    }

    private static String extractDomain(String url, JsonNode publisher) {
        String site = text(publisher, "site");
        if (site != null && !site.isBlank()) {
            String clean = site.trim().toLowerCase(Locale.ROOT);
            return clean.startsWith("www.") ? clean.substring(4) : clean;
        }
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            if (host == null) {
                return null;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.startsWith("www.") ? lower.substring(4) : lower;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String text(JsonNode node, String field) {
        if (node == null) {
            return null;
        }
        JsonNode child = node.get(field);
        return (child == null || child.isNull()) ? null : child.asText();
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
}
