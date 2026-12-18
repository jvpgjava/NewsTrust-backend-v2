package com.newstrust.infrastructure.adapter.out.extractor;

import com.newstrust.domain.guardrail.InputGuard;
import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.ExtractedArticle;
import com.newstrust.domain.port.out.ArticleExtractorPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extrator HTML protegido contra SSRF e DNS rebinding:
 * - Valida esquema e host publico via {@link InputGuard};
 * - Resolve DNS e bloqueia qualquer IP privado, loopback, link-local ou multicast;
 * - Segue no maximo 3 redirecionamentos manuais (revalidando cada destino);
 * - Limita o tamanho da resposta a 1 MB e timeout configuravel;
 * - Extrai titulo (og:title / h1 / title), autor, data e corpo limpo da materia.
 */
@Component
public class SsrfSafeArticleExtractorAdapter implements ArticleExtractorPort {

    private static final int MAX_REDIRECTS = 3;
    private static final int MAX_BYTES = 1_048_576; // 1 MB
    private static final int MAX_CONTENT_CHARS = 8_000;

    private static final Pattern META_OG_TITLE = Pattern.compile(
            "<meta[^>]+property=[\"']og:title[\"'][^>]+content=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern META_OG_TITLE_REV = Pattern.compile(
            "<meta[^>]+content=[\"']([^\"']+)[\"'][^>]+property=[\"']og:title[\"']",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern META_AUTHOR = Pattern.compile(
            "<meta[^>]+name=[\"']author[\"'][^>]+content=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern META_PUBLISHED = Pattern.compile(
            "<meta[^>]+property=[\"']article:published_time[\"'][^>]+content=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern TITLE_TAG = Pattern.compile("<title[^>]*>([\\s\\S]*?)</title>", Pattern.CASE_INSENSITIVE);
    private static final Pattern H1_TAG = Pattern.compile("<h1[^>]*>([\\s\\S]*?)</h1>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ARTICLE_TAG = Pattern.compile("<article[^>]*>([\\s\\S]*?)</article>", Pattern.CASE_INSENSITIVE);
    private static final Pattern PARAGRAPH_TAG = Pattern.compile("<p[^>]*>([\\s\\S]*?)</p>", Pattern.CASE_INSENSITIVE);
    private static final Pattern NOISE_BLOCKS = Pattern.compile(
            "<(script|style|noscript|nav|footer|aside|header|svg)[^>]*>[\\s\\S]*?</\\1>",
            Pattern.CASE_INSENSITIVE
    );

    private final int timeoutSeconds;
    private volatile HttpClient http;

    public SsrfSafeArticleExtractorAdapter(
            @Value("${newstrust.extractor.timeout-seconds:8}") int timeoutSeconds
    ) {
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
    }

    @Override
    public ExtractedArticle extract(String rawUrl) {
        URI current = normalizeAndValidateUri(rawUrl);

        try {
            for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
                ensurePublicDns(current.getHost());

                HttpRequest request = HttpRequest.newBuilder(current)
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("User-Agent", "NewsTrust/2.1 (media-literacy-article-extractor; educational)")
                        .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.1")
                        .GET()
                        .build();

                HttpResponse<InputStream> response = client().send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = response.statusCode();

                if (status >= 300 && status < 400) {
                    String location = response.headers().firstValue("location").orElse(null);
                    response.body().close();
                    if (location == null || location.isBlank() || hop == MAX_REDIRECTS) {
                        throw new IllegalArgumentException("Redirecionamento invalido ou excessivo ao acessar a URL.");
                    }
                    URI next = current.resolve(location.trim());
                    current = normalizeAndValidateUri(next.toString());
                    continue;
                }

                if (status >= 400) {
                    response.body().close();
                    throw new IllegalArgumentException("A pagina retornou erro HTTP " + status + " e nao pode ser extraida.");
                }

                String contentType = response.headers().firstValue("content-type").orElse("").toLowerCase(Locale.ROOT);
                if (!contentType.isBlank() && !contentType.contains("html") && !contentType.contains("text/plain")) {
                    response.body().close();
                    throw new IllegalArgumentException("Tipo de conteudo nao suportado para extracao de artigo: " + contentType);
                }

                String html = readBounded(response.body(), MAX_BYTES);
                String domain = InputGuard.validateAndExtractPublicDomain(current.toString());
                return parseHtml(current.toString(), domain, html);
            }
            throw new IllegalArgumentException("Numero maximo de redirecionamentos excedido.");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Nao foi possivel carregar o conteudo da URL informada: " + e.getMessage(), e);
        }
    }

    /**
     * Pura e testavel sem rede: extrai titulo, metadados e corpo limpo de um documento HTML.
     */
    public static ExtractedArticle parseHtml(String url, String domain, String html) {
        if (html == null || html.isBlank()) {
            throw new IllegalArgumentException("Pagina sem conteudo HTML legivel.");
        }

        String title = firstMatch(html, META_OG_TITLE, META_OG_TITLE_REV, H1_TAG, TITLE_TAG);
        String author = firstMatch(html, META_AUTHOR);
        String publishedAt = firstMatch(html, META_PUBLISHED);

        String cleanedHtml = NOISE_BLOCKS.matcher(html).replaceAll(" ");
        String scope = cleanedHtml;
        Matcher articleMatcher = ARTICLE_TAG.matcher(cleanedHtml);
        if (articleMatcher.find()) {
            scope = articleMatcher.group(1);
        }

        List<String> paragraphs = new ArrayList<>();
        Matcher pMatcher = PARAGRAPH_TAG.matcher(scope);
        while (pMatcher.find()) {
            String text = decodeAndStrip(pMatcher.group(1));
            if (text.length() >= 30) {
                paragraphs.add(text);
            }
        }
        // Fallback para paginas sem <article> ou com paragrafos fora do <article>
        if (paragraphs.isEmpty() && scope != cleanedHtml) {
            Matcher fallbackMatcher = PARAGRAPH_TAG.matcher(cleanedHtml);
            while (fallbackMatcher.find()) {
                String text = decodeAndStrip(fallbackMatcher.group(1));
                if (text.length() >= 30) {
                    paragraphs.add(text);
                }
            }
        }

        String body = SafeText.sanitizeForLlm(String.join("\n\n", paragraphs), MAX_CONTENT_CHARS);
        String cleanTitle = SafeText.sanitizeForLlm(decodeAndStrip(title), 300);

        if (cleanTitle.isBlank()) {
            throw new IllegalArgumentException("Nao foi possivel identificar o titulo da noticia na pagina.");
        }
        if (body.length() < 40) {
            throw new IllegalArgumentException(
                    "Nao foi possivel extrair texto suficiente da pagina (pode exigir login, paywall ou JavaScript). Cole o texto manualmente.");
        }

        return new ExtractedArticle(
                url,
                domain,
                cleanTitle,
                body,
                author == null || author.isBlank() ? null : SafeText.sanitizeForLlm(decodeAndStrip(author), 120),
                publishedAt == null || publishedAt.isBlank() ? null : SafeText.sanitizeForLlm(publishedAt, 60)
        );
    }

    private static URI normalizeAndValidateUri(String rawUrl) {
        InputGuard.validateAndExtractPublicDomain(rawUrl);
        String trimmed = rawUrl.trim();
        URI uri = URI.create(trimmed.contains("://") ? trimmed : "https://" + trimmed);
        if (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("Esquema de URL nao permitido: " + uri.getScheme());
        }
        return uri;
    }

    private static void ensurePublicDns(String host) throws Exception {
        InetAddress[] addresses = InetAddress.getAllByName(host);
        if (addresses.length == 0) {
            throw new IllegalArgumentException("Nao foi possivel resolver o dominio: " + host);
        }
        for (InetAddress address : addresses) {
            if (address.isAnyLocalAddress()
                    || address.isLoopbackAddress()
                    || address.isLinkLocalAddress()
                    || address.isSiteLocalAddress()
                    || address.isMulticastAddress()) {
                throw new IllegalArgumentException("Acesso bloqueado: o dominio resolve para endereco interno/privado.");
            }
        }
    }

    private static String readBounded(InputStream in, int maxBytes) throws Exception {
        try (InputStream stream = in) {
            byte[] buffer = stream.readNBytes(maxBytes);
            return new String(buffer, StandardCharsets.UTF_8);
        }
    }

    private static String firstMatch(String html, Pattern... patterns) {
        for (Pattern pattern : patterns) {
            Matcher matcher = pattern.matcher(html);
            if (matcher.find()) {
                String value = decodeAndStrip(matcher.group(1));
                if (!value.isBlank()) {
                    return value;
                }
            }
        }
        return "";
    }

    private static String decodeAndStrip(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replaceAll("(?s)<[^>]*>", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&nbsp;", " ")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replaceAll("\\s+", " ")
                .trim();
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
