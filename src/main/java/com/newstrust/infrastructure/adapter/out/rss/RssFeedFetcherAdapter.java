package com.newstrust.infrastructure.adapter.out.rss;

import com.newstrust.domain.guardrail.SafeText;
import com.newstrust.domain.model.RssFeedItem;
import com.newstrust.domain.port.out.TrustedRssFeedPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Coletor de feeds RSS oficiais de agencias de checagem e jornalismo de referencia
 * com parser XML endurecido contra XXE (DTD e entidades externas desabilitadas).
 */
@Component
public class RssFeedFetcherAdapter implements TrustedRssFeedPort {

    private static final Logger log = LoggerFactory.getLogger(RssFeedFetcherAdapter.class);

    private static final List<FeedDefinition> ALLOWLISTED_FEEDS = List.of(
            new FeedDefinition("agenciabrasil.ebc.com.br", "https://agenciabrasil.ebc.com.br/rss/ultimasnoticias/feed.xml", false),
            new FeedDefinition("aosfatos.org", "https://www.aosfatos.org/noticias/feed/", true),
            new FeedDefinition("boatos.org", "https://www.boatos.org/feed", true),
            new FeedDefinition("e-farsas.com", "https://www.e-farsas.com/feed", true),
            new FeedDefinition("g1.globo.com", "https://g1.globo.com/rss/g1/fato-ou-fake/", true),
            new FeedDefinition("chequeado.com", "https://chequeado.com/feed/", true),
            new FeedDefinition("maldita.es", "https://maldita.es/rss/", true),
            new FeedDefinition("snopes.com", "https://www.snopes.com/feed/", true)
    );

    private final boolean enabled;
    private final int timeoutSeconds;
    private volatile HttpClient http;

    public RssFeedFetcherAdapter(
            @Value("${newstrust.feeds.enabled:true}") boolean enabled,
            @Value("${newstrust.feeds.timeout-seconds:6}") int timeoutSeconds
    ) {
        this.enabled = enabled;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
    }

    @Override
    public List<RssFeedItem> fetchRecentItems(int maxPerFeed) {
        if (!enabled || maxPerFeed <= 0) {
            return List.of();
        }
        List<RssFeedItem> all = new ArrayList<>();
        for (FeedDefinition feed : ALLOWLISTED_FEEDS) {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(feed.feedUrl()))
                        .timeout(Duration.ofSeconds(timeoutSeconds))
                        .header("User-Agent", "NewsTrust/2.2 (media-literacy-rss-sync; educational)")
                        .header("Accept", "application/rss+xml, application/xml, text/xml")
                        .GET()
                        .build();
                HttpResponse<String> resp = client().send(req, HttpResponse.BodyHandlers.ofString());
                if (resp.statusCode() >= 200 && resp.statusCode() < 300) {
                    all.addAll(parseRssXml(resp.body(), feed.domain(), feed.factCheckingAgency(), maxPerFeed));
                }
            } catch (Exception e) {
                log.debug("Feed RSS indisponivel ({}): {}", feed.domain(), e.getMessage());
            }
        }
        return List.copyOf(all);
    }

    /**
     * Parser XML endurecido contra XXE (pura e testavel sem rede).
     */
    public static List<RssFeedItem> parseRssXml(String xml, String sourceDomain, boolean factChecker, int maxItems) {
        if (xml == null || xml.isBlank() || maxItems <= 0) {
            return List.of();
        }
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);

            DocumentBuilder builder = factory.newDocumentBuilder();
            Document doc = builder.parse(new InputSource(new StringReader(xml.trim())));
            NodeList items = doc.getElementsByTagName("item");

            List<RssFeedItem> out = new ArrayList<>();
            for (int i = 0; i < items.getLength() && out.size() < maxItems; i++) {
                Node node = items.item(i);
                if (!(node instanceof Element el)) {
                    continue;
                }
                String title = SafeText.sanitizeForLlm(stripTags(childText(el, "title")), 240);
                String link = childText(el, "link").trim();
                String desc = SafeText.sanitizeForLlm(stripTags(childText(el, "description")), 1200);
                Instant pubDate = parsePubDate(childText(el, "pubDate"));

                if (!title.isBlank() && link.startsWith("https://")) {
                    out.add(new RssFeedItem(title, desc.isBlank() ? title : desc, link, sourceDomain, factChecker, pubDate));
                }
            }
            return List.copyOf(out);
        } catch (Exception e) {
            log.debug("Falha ao processar XML RSS de {}: {}", sourceDomain, e.getMessage());
            return List.of();
        }
    }

    private static String childText(Element parent, String tagName) {
        NodeList list = parent.getElementsByTagName(tagName);
        if (list.getLength() == 0 || list.item(0) == null) {
            return "";
        }
        return list.item(0).getTextContent() == null ? "" : list.item(0).getTextContent().trim();
    }

    private static String stripTags(String raw) {
        return raw.replaceAll("(?s)<[^>]*>", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private static Instant parsePubDate(String raw) {
        if (raw == null || raw.isBlank()) {
            return Instant.now();
        }
        try {
            return ZonedDateTime.parse(raw.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (Exception ignored) {
            return Instant.now();
        }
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

    private record FeedDefinition(String domain, String feedUrl, boolean factCheckingAgency) {
    }
}
