package com.newstrust.domain.port.out;

import com.newstrust.domain.model.ExternalEvidence;

import java.util.List;

/**
 * Porta de saida para verificacao cruzada externa em fontes jornalisticas e agencias
 * de checagem de fatos em allowlist (artigo, Secao 3.2: "V consulta noticias processadas
 * e resultados externos em busca de evidencias de confirmacao ou contradicao").
 */
public interface ExternalVerificationPort {

    List<ExternalEvidence> searchEvidence(String title, String content, int maxResults);
}
