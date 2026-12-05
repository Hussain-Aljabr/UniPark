package com.campus.parking.security;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Deny-list of admin token IDs (jti) that were explicitly logged out
 * before they expired. Entries are dropped once the token would have
 * expired anyway, so the map stays tiny.
 *
 * The list is in memory, so instead of persisting it, every admin token
 * issued before this server started is treated as revoked
 * ({@link #issuedBeforeStartup}). A restart therefore logs every admin
 * out, and a logged-out token can never become valid again. Running
 * several instances behind a load balancer would need a shared store.
 * Password changes don't rely on this list at all: they bump
 * AdminUser.credentialsChangedAt, which invalidates every older token.
 */
@Service
public class TokenRevocationService {

    private final Map<String, Instant> revoked = new ConcurrentHashMap<>();

    // JWT iat has second precision, so compare at second precision.
    private final Instant startedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);

    public void revoke(String jti, Instant expiresAt) {
        if (jti != null && expiresAt != null && expiresAt.isAfter(Instant.now())) {
            revoked.put(jti, expiresAt);
        }
    }

    public boolean isRevoked(String jti) {
        return jti != null && revoked.containsKey(jti);
    }

    public boolean issuedBeforeStartup(Instant issuedAt) {
        return issuedAt == null || issuedAt.isBefore(startedAt);
    }

    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void purgeExpired() {
        Instant now = Instant.now();
        revoked.values().removeIf(exp -> exp.isBefore(now));
    }
}
