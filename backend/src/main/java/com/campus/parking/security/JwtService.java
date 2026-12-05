package com.campus.parking.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Issues and validates the two kinds of JWT this app uses:
 *
 * <ul>
 *   <li><b>Device tokens</b> ({@code typ=device}) — the anonymous driver
 *       identity. The only claim is a random UUID; no username, password
 *       or student identity anywhere.</li>
 *   <li><b>Admin tokens</b> ({@code typ=admin}) — short-lived session
 *       tokens for the admin panel, issued only after a successful
 *       username/password login and delivered in an HttpOnly cookie.</li>
 * </ul>
 *
 * The {@code typ} claim is checked on every parse so a device token can
 * never be replayed as an admin token (or vice versa), even though both
 * are signed with the same key.
 *
 * Signing key: taken from {@code security.jwt.secret} (env JWT_SECRET,
 * at least 32 bytes). If that's unset, a random key is generated at
 * startup with a warning — every token, device and admin, is then
 * invalidated on restart.
 */
@Service
public class JwtService {

    static final String TYPE_CLAIM = "typ";
    static final String TYPE_DEVICE = "device";
    static final String TYPE_ADMIN = "admin";

    private static final Duration DEVICE_TOKEN_VALIDITY = Duration.ofDays(30);

    private final SecretKey signingKey;
    private final boolean ephemeralKey;
    private final Duration adminTokenValidity;

    public JwtService(@Value("${security.jwt.secret:}") String secret,
                      @Value("${security.admin.session-minutes:60}") long adminSessionMinutes) {
        if (secret == null || secret.isBlank()) {
            this.signingKey = Keys.secretKeyFor(io.jsonwebtoken.SignatureAlgorithm.HS256);
            this.ephemeralKey = true;
        } else {
            byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < 32) {
                throw new IllegalStateException("security.jwt.secret (JWT_SECRET) must be at least 32 bytes long");
            }
            this.signingKey = Keys.hmacShaKeyFor(bytes);
            this.ephemeralKey = false;
        }
        this.adminTokenValidity = Duration.ofMinutes(Math.max(1, adminSessionMinutes));
    }

    public boolean isEphemeralKey() {
        return ephemeralKey;
    }

    public Duration getAdminTokenValidity() {
        return adminTokenValidity;
    }

    // ==================== Device tokens ====================

    /**
     * Generates a brand-new device identity: a random UUID wrapped in a
     * signed JWT. Called once per device, the first time it connects.
     */
    public IssuedToken issueDeviceToken() {
        String deviceId = UUID.randomUUID().toString();
        Date now = new Date();
        Date expiry = new Date(now.getTime() + DEVICE_TOKEN_VALIDITY.toMillis());

        String token = Jwts.builder()
                .setSubject(deviceId)
                .claim(TYPE_CLAIM, TYPE_DEVICE)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(signingKey)
                .compact();

        return new IssuedToken(deviceId, token);
    }

    /**
     * Validates a device token and extracts its UUID. Returns null on any
     * invalid/expired token, and on admin tokens. Tokens with no typ claim
     * are accepted as device tokens for backward compatibility with tokens
     * issued before the claim existed.
     */
    public String extractDeviceId(String token) {
        Claims claims = parse(token);
        if (claims == null) {
            return null;
        }
        Object type = claims.get(TYPE_CLAIM);
        if (type != null && !TYPE_DEVICE.equals(type)) {
            return null;
        }
        return claims.getSubject();
    }

    // ==================== Admin tokens ====================

    public IssuedAdminToken issueAdminToken(String username) {
        Instant now = Instant.now();
        Instant expiry = now.plus(adminTokenValidity);
        String jti = UUID.randomUUID().toString();

        String token = Jwts.builder()
                .setSubject(username)
                .setId(jti)
                .claim(TYPE_CLAIM, TYPE_ADMIN)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(expiry))
                .signWith(signingKey)
                .compact();

        return new IssuedAdminToken(token, jti, expiry);
    }

    /** Returns null for anything that isn't a valid, unexpired admin token. */
    public AdminClaims parseAdminToken(String token) {
        Claims claims = parse(token);
        if (claims == null || !TYPE_ADMIN.equals(claims.get(TYPE_CLAIM))
                || claims.getSubject() == null || claims.getId() == null
                || claims.getIssuedAt() == null || claims.getExpiration() == null) {
            return null;
        }
        return new AdminClaims(claims.getSubject(), claims.getId(),
                claims.getIssuedAt().toInstant(), claims.getExpiration().toInstant());
    }

    private Claims parse(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        try {
            return Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    public record IssuedToken(String deviceId, String token) {
    }

    public record IssuedAdminToken(String token, String jti, Instant expiresAt) {
    }

    public record AdminClaims(String username, String jti, Instant issuedAt, Instant expiresAt) {
    }
}
