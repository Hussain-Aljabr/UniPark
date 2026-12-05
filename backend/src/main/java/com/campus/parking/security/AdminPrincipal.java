package com.campus.parking.security;

import java.time.Instant;

/**
 * What JwtAuthFilter places in the SecurityContext for a request carrying
 * a valid admin session cookie.
 */
public record AdminPrincipal(String username, String jti, Instant expiresAt, boolean mustChangePassword) {

    public static final String ROLE_ADMIN = "ROLE_ADMIN";
    /** Logged in, but must change a bootstrap password before using any other admin route. */
    public static final String ROLE_ADMIN_PENDING = "ROLE_ADMIN_PENDING";

    @Override
    public String toString() {
        return username;
    }
}
