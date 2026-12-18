package com.newstrust.domain.port.in;

import com.newstrust.domain.model.FeedSyncReport;

/**
 * Caso de uso para sincronizar feeds RSS oficiais de agencias de checagem e
 * jornalismo de referencia (Agencia Brasil, Aos Fatos, Lupa, Boatos.org, G1 Fato ou Fake)
 * mantendo a base RAG/pgvector atualizada para breaking news e boatos recentes.
 */
public interface SyncTrustedFeedsUseCase {

    FeedSyncReport syncNow(int maxPerFeed);
}
