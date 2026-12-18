package com.newstrust.application.service;

import com.newstrust.domain.guardrail.InputGuard;

/**
 * Extrai e valida o dominio publico (host, sem "www.") de uma URL, delegando
 * ao {@link InputGuard} para proteger contra SSRF e esquemas inseguros.
 */
final class UrlDomainExtractor {

    private UrlDomainExtractor() {
    }

    static String extract(String url) {
        return InputGuard.validateAndExtractPublicDomain(url);
    }
}
