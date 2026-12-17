package com.codeatlas.cache;

import java.time.Duration;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Lightweight, dependency-free, thread-safe bounded LRU + TTL cache suitable for
 * memory-constrained deployments.
 */
public class ShortTtlCache<K, V> {

    private record CacheEntry<V>(V value, long expiresAtNanos) {
        boolean isExpired(long nowNanos) {
            return nowNanos >= expiresAtNanos;
        }
    }

    private final int maxEntries;
    private final long ttlNanos;
    private final Map<K, CacheEntry<V>> entries;

    public ShortTtlCache(int maxEntries, Duration ttl) {
        this.maxEntries = Math.max(1, maxEntries);
        this.ttlNanos = Math.max(1L, ttl.toNanos());
        this.entries = new LinkedHashMap<K, CacheEntry<V>>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, CacheEntry<V>> eldest) {
                return size() > ShortTtlCache.this.maxEntries;
            }
        };
    }

    public synchronized Optional<V> get(K key) {
        if (key == null) {
            return Optional.empty();
        }
        CacheEntry<V> entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.isExpired(System.nanoTime())) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public synchronized void put(K key, V value) {
        if (key == null || value == null) {
            return;
        }
        entries.put(key, new CacheEntry<>(value, System.nanoTime() + ttlNanos));
    }

    public synchronized void invalidate(K key) {
        if (key != null) {
            entries.remove(key);
        }
    }

    public synchronized void invalidateIf(Predicate<K> keyPredicate) {
        if (keyPredicate == null) {
            return;
        }
        Iterator<K> iterator = entries.keySet().iterator();
        while (iterator.hasNext()) {
            if (keyPredicate.test(iterator.next())) {
                iterator.remove();
            }
        }
    }

    public synchronized void clear() {
        entries.clear();
    }
}
