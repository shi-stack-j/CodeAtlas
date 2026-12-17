package com.codeatlas.cache;

import com.codeatlas.entity.Role;
import com.codeatlas.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Short-lived bounded cache for authenticated JWT principal state (id, role, enabled)
 * to eliminate redundant per-request SELECT queries against remote TiDB.
 */
@Component
public class AuthPrincipalCache {

    public record CachedPrincipal(UUID id, Role role, boolean enabled) {
    }

    private final ShortTtlCache<UUID, CachedPrincipal> cache =
            new ShortTtlCache<>(1000, Duration.ofSeconds(15));
    private final UserRepository userRepository;

    public AuthPrincipalCache(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public Optional<CachedPrincipal> resolveActivePrincipal(UUID userId) {
        if (userId == null) {
            return Optional.empty();
        }
        Optional<CachedPrincipal> cached = cache.get(userId);
        if (cached.isPresent()) {
            return cached.filter(CachedPrincipal::enabled);
        }

        Optional<UserRepository.UserAuthProjection> loaded = userRepository.findAuthProjectionById(userId);
        if (loaded.isEmpty()) {
            return Optional.empty();
        }

        UserRepository.UserAuthProjection projection = loaded.get();
        CachedPrincipal entry = new CachedPrincipal(projection.id(), projection.role(), projection.enabled());
        cache.put(userId, entry);
        return entry.enabled() ? Optional.of(entry) : Optional.empty();
    }

    public void evict(UUID userId) {
        cache.invalidate(userId);
    }
}
