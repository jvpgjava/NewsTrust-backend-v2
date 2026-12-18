package com.newstrust.infrastructure.adapter.in.web.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Protege rotas operacionais/administrativas (ex: POST /api/feeds/sync e, opcionalmente,
 * exportacao CSV do piloto) via chave estatica em cabecalho X-Admin-Key com comparacao em
 * tempo constante. Quando a chave nao esta configurada (ambiente local de desenvolvimento),
 * o filtro permite a passagem automaticamente.
 */
@Component
public class AdminApiKeyFilter extends OncePerRequestFilter {

    public static final String ADMIN_KEY_HEADER = "X-Admin-Key";

    private final byte[] expectedKeyBytes;
    private final boolean protectPilotExport;

    public AdminApiKeyFilter(
            @Value("${newstrust.security.admin-api-key:}") String adminApiKey,
            @Value("${newstrust.security.protect-pilot-export:false}") boolean protectPilotExport
    ) {
        String trimmed = adminApiKey == null ? "" : adminApiKey.trim();
        this.expectedKeyBytes = trimmed.isEmpty() ? new byte[0] : trimmed.getBytes(StandardCharsets.UTF_8);
        this.protectPilotExport = protectPilotExport;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (expectedKeyBytes.length == 0) {
            return true;
        }
        String path = request.getRequestURI();
        String method = request.getMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        boolean isFeedSync = "POST".equalsIgnoreCase(method) && "/api/feeds/sync".equals(path);
        boolean isPilotCsv = protectPilotExport
                && "GET".equalsIgnoreCase(method)
                && "/api/pilot/export.csv".equals(path);
        return !isFeedSync && !isPilotCsv;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String provided = request.getHeader(ADMIN_KEY_HEADER);
        byte[] providedBytes = provided == null ? new byte[0] : provided.trim().getBytes(StandardCharsets.UTF_8);

        if (providedBytes.length == 0 || !MessageDigest.isEqual(expectedKeyBytes, providedBytes)) {
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
            response.getWriter().write(
                    "{\"title\":\"Chave administrativa invalida ou ausente\",\"status\":401,"
                            + "\"detail\":\"Informe um cabecalho X-Admin-Key valido para acessar esta rota operacional.\"}"
            );
            return;
        }

        filterChain.doFilter(request, response);
    }
}
