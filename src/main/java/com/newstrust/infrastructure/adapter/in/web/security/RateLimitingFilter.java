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
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Rate limiter por janela deslizante de 60 segundos por IP (inspirado no RateLimitingFilter
 * do MalhaAI), protegendo os endpoints de analise com IA/web contra abuso e exaustao de cota.
 * Retorna erro no padrao RFC 7807 (application/problem+json) coerente com o GlobalExceptionHandler.
 */
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_BUCKETS_BEFORE_SWEEP = 1_000;

    private final Map<String, Deque<Long>> requestsByKey = new ConcurrentHashMap<>();
    private final boolean enabled;
    private final boolean trustProxy;
    private final int analysisPerMinute;
    private final int graphPerMinute;

    public RateLimitingFilter(
            @Value("${newstrust.security.rate-limit.enabled:true}") boolean enabled,
            @Value("${newstrust.security.trust-proxy:false}") boolean trustProxy,
            @Value("${newstrust.security.rate-limit.analysis-per-minute:20}") int analysisPerMinute,
            @Value("${newstrust.security.rate-limit.graph-per-minute:60}") int graphPerMinute
    ) {
        this.enabled = enabled;
        this.trustProxy = trustProxy;
        this.analysisPerMinute = analysisPerMinute;
        this.graphPerMinute = graphPerMinute;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || bucketFor(request.getRequestURI()) == null;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Bucket bucket = bucketFor(request.getRequestURI());
        if (bucket == null) {
            filterChain.doFilter(request, response);
            return;
        }

        long now = Instant.now().toEpochMilli();
        if (requestsByKey.size() > MAX_BUCKETS_BEFORE_SWEEP) {
            evictExpiredBuckets(now);
        }

        int limit = bucket == Bucket.ANALYSIS ? analysisPerMinute : graphPerMinute;
        String key = bucket.name() + "|" + clientIp(request);
        Deque<Long> timestamps = requestsByKey.computeIfAbsent(key, _ -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
                response.getWriter().write(
                        "{\"title\":\"Limite de requisicoes excedido\",\"status\":429,"
                                + "\"detail\":\"Muitas requisicoes em um curto periodo. Tente novamente em instantes.\"}"
                );
                return;
            }
            timestamps.addLast(now);
        }
        filterChain.doFilter(request, response);
    }

    private void evictExpiredBuckets(long now) {
        requestsByKey.entrySet().removeIf(entry -> {
            Deque<Long> queue = entry.getValue();
            synchronized (queue) {
                while (!queue.isEmpty() && now - queue.peekFirst() > WINDOW_MS) {
                    queue.pollFirst();
                }
                return queue.isEmpty();
            }
        });
    }

    private static Bucket bucketFor(String path) {
        if (path == null) {
            return null;
        }
        if (path.startsWith("/api/analysis")) {
            return Bucket.ANALYSIS;
        }
        if (path.startsWith("/api/graph")) {
            return Bucket.GRAPH;
        }
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        if (trustProxy) {
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                return forwarded.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    private enum Bucket {
        ANALYSIS,
        GRAPH
    }
}
