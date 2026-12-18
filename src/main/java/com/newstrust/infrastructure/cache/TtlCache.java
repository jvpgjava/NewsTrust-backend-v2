package com.newstrust.infrastructure.cache;

import java.time.Duration;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cache concorrente em memoria com TTL e limite maximo de entradas para reduzir
 * latencia e proteger cotas de APIs externas (ScamAdviser, Google Fact Check, busca web).
 */
public class TtlCache<K, V> {

    private final ConcurrentHashMap<K, CacheEntry<V>> store = new ConcurrentHashMap<>();
    private final long ttlMillis;
    private final int maxEntries;

    public TtlCache(Duration ttl, int maxEntries) {
        this.ttlMillis = Math.max(1_000L, ttl.toMillis());
        this.maxEntries = Math.max(16, maxEntries);
    }

    public Optional<V> get(K key) {
        if (key == null) {
            return Optional.empty();
        }
        CacheEntry<V> entry = store.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (System.currentTimeMillis() > entry.expiresAtMillis()) {
            store.remove(key, entry);
            return Optional.empty();
        }
        return Optional.ofNullable(entry.value());
    }

    public void put(K key, V value) {
        if (key == null || value == null) {
            return;
        }
        if (store.size() >= maxEntries) {
            evictExpiredOrOldest();
        }
        store.put(key, new CacheEntry<>(value, System.currentTimeMillis() + ttlMillis));
    }

    public int size() {
        return store.size();
    }

    private void evictExpiredOrOldest() {
        long now = System.currentTimeMillis();
        store.entrySet().removeIf(e -> now > e.getValue().expiresAtMillis());
        if (store.size() >= maxEntries) {
            int toRemove = Math.max(1, maxEntries / 4);
            Iterator<Map.Entry<K, CacheEntry<V>>> it = store.entrySet().iterator();
            while (it.hasNext() && toRemove-- > 0) {
                it.next();
                it.remove();
            }
        }
    }

    private record CacheEntry<V>(V value, long expiresAtMillis) {
    }
}
