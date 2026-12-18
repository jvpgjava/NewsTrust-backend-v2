package com.newstrust.infrastructure.adapter.out.reputation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.newstrust.infrastructure.cache.TtlCache;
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
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Consulta a idade real de registro de um dominio via protocolo publico e gratuito RDAP
 * (padrao oficial IANA / Registro.br, sem necessidade de chave de API):
 * - Dominios .br -> https://rdap.registro.br/domain/{dominio}
 * - Demais dominios -> https://rdap.org/domain/{dominio}
 * <p>
 * Dominios recem-criados (< 90 dias) sao forte sinal de sites efemeros de desinformacao;
 * dominios consolidados (>= 5 anos) adicionam confianca estrutural ao fator R.
 */
@Component
public class RdapDomainAgeAdapter {

    private static final Logger log = LoggerFactory.getLogger(RdapDomainAgeAdapter.class);
    private static final Set<String> SECOND_LEVEL_TLDS = Set.of(
            "com.br", "org.br", "net.br", "gov.br", "edu.br", "jus.br", "leg.br",
            "co.uk", "org.uk", "com.au", "com.ar", "com.mx", "com.pt"
    );

    private final boolean enabled;
    private final int timeoutSeconds;
    private final ObjectMapper objectMapper;
    private final TtlCache<String, Optional<AgeAssessment>> cache = new TtlCache<>(Duration.ofHours(24), 1000);
    private volatile HttpClient http;

    public RdapDomainAgeAdapter(
            @Value("${newstrust.reputation.rdap.enabled:true}") boolean enabled,
            @Value("${newstrust.reputation.rdap.timeout-seconds:4}") int timeoutSeconds,
            ObjectMapper objectMapper
    ) {
        this.enabled = enabled;
        this.timeoutSeconds = Math.max(2, timeoutSeconds);
        this.objectMapper = objectMapper;
    }

    public Optional<AgeAssessment> lookupDomainAge(String domain) {
        if (!enabled || domain == null || domain.isBlank()) {
            return Optional.empty();
        }
        String registrable = extractRegistrableDomain(domain);
        if (registrable.isBlank()) {
            return Optional.empty();
        }

        Optional<Optional<AgeAssessment>> cached = cache.get(registrable);
        if (cached.isPresent()) {
            return cached.get();
        }

        Optional<AgeAssessment> resolved = fetchRdap(registrable)
                .map(regDate -> evaluateAge(regDate, Instant.now()));
        cache.put(registrable, resolved);
        return resolved;
    }

    private Optional<Instant> fetchRdap(String registrableDomain) {
        try {
            String endpoint = registrableDomain.endsWith(".br")
                    ? "https://rdap.registro.br/domain/"
                    : "https://rdap.org/domain/";
            URI uri = URI.create(endpoint + URLEncoder.encode(registrableDomain, StandardCharsets.UTF_8));

            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .header("Accept", "application/rdap+json, application/json")
                    .header("User-Agent", "NewsTrust/2.2 (media-literacy-reputation; educational)")
                    .GET()
                    .build();

            HttpResponse<String> response = client().send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return Optional.empty();
            }
            return parseRegistrationDate(response.body());
        } catch (Exception e) {
            log.debug("Consulta RDAP indisponivel para {}: {}", registrableDomain, e.getMessage());
            return Optional.empty();
        }
    }

    public Optional<Instant> parseRegistrationDate(String json) {
        if (json == null || json.isBlank()) {
            return Optional.empty();
        }
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode events = root.get("events");
            if (events == null || !events.isArray()) {
                return Optional.empty();
            }
            for (JsonNode event : events) {
                JsonNode action = event.get("eventAction");
                JsonNode date = event.get("eventDate");
                if (action != null && date != null
                        && "registration".equalsIgnoreCase(action.asText(""))) {
                    return parseFlexibleInstant(date.asText(""));
                }
            }
            return Optional.empty();
        } catch (Exception ignored) {
            return Optional.empty();
        }
    }

    public static AgeAssessment evaluateAge(Instant registrationDate, Instant now) {
        long ageDays = Math.max(0L, ChronoUnit.DAYS.between(registrationDate, now));
        if (ageDays < 30) {
            return new AgeAssessment(ageDays, -30.0,
                    "Domínio muito recente (registrado há " + ageDays + " dias via RDAP) — padrão comum em sites efêmeros.");
        }
        if (ageDays < 90) {
            return new AgeAssessment(ageDays, -20.0,
                    "Domínio recém-registrado (há " + ageDays + " dias via RDAP).");
        }
        if (ageDays < 365) {
            return new AgeAssessment(ageDays, -8.0,
                    "Domínio com menos de 1 ano de registro (" + ageDays + " dias via RDAP).");
        }
        long years = ageDays / 365;
        if (years >= 5) {
            return new AgeAssessment(ageDays, +12.0,
                    "Domínio consolidado com mais de " + years + " anos de registro contínuo (RDAP).");
        }
        return new AgeAssessment(ageDays, 0.0,
                "Domínio registrado há aproximadamente " + years + " ano(s) (RDAP).");
    }

    static String extractRegistrableDomain(String rawDomain) {
        String clean = rawDomain.trim().toLowerCase(Locale.ROOT);
        if (clean.startsWith("www.")) {
            clean = clean.substring(4);
        }
        String[] parts = clean.split("\\.");
        if (parts.length <= 2) {
            return clean;
        }
        String lastTwo = parts[parts.length - 2] + "." + parts[parts.length - 1];
        if (SECOND_LEVEL_TLDS.contains(lastTwo) && parts.length >= 3) {
            return parts[parts.length - 3] + "." + lastTwo;
        }
        return lastTwo;
    }

    private static Optional<Instant> parseFlexibleInstant(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(raw.trim()));
        } catch (Exception ignored) {
            try {
                if (raw.length() >= 10) {
                    LocalDate ld = LocalDate.parse(raw.substring(0, 10));
                    return Optional.of(ld.atStartOfDay().toInstant(ZoneOffset.UTC));
                }
            } catch (Exception ignored2) {
                // formato desconhecido
            }
            return Optional.empty();
        }
    }

    private HttpClient client() {
        HttpClient local = this.http;
        if (local == null) {
            synchronized (this) {
                if (this.http == null) {
                    this.http = HttpClient.newBuilder()
                            .connectTimeout(Duration.ofSeconds(Math.min(4, timeoutSeconds)))
                            .followRedirects(HttpClient.Redirect.NEVER)
                            .build();
                }
                local = this.http;
            }
        }
        return local;
    }

    public record AgeAssessment(long ageDays, double scoreDelta, String signal) {
    }
}
