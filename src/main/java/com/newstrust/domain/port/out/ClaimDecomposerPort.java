package com.newstrust.domain.port.out;

import java.util.List;

/**
 * Decompoe uma noticia em 1 a 4 alegacoes atomicas verificaveis (separando fatos de opinioes).
 */
public interface ClaimDecomposerPort {

    List<String> decompose(String title, String content);
}
