package com.campus.parking.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.util.Set;

/**
 * CSRF defense-in-depth for the cookie-authenticated admin API.
 *
 * The session cookie is already SameSite=Strict, but this also rejects any
 * state-changing request (POST/PUT/PATCH/DELETE) to /api/admin/** whose
 * Origin (or, failing that, Referer) header names a different site than
 * the one being called. Browsers always send Origin on cross-origin
 * fetch/form POSTs, so a forged request from another site is refused
 * before it reaches a controller. Non-browser clients (curl, scripts)
 * send neither header and are let through to normal authentication.
 *
 * Not a @Component on purpose — SecurityConfig instantiates it so it only
 * runs inside the security filter chain.
 */
public class OriginCheckFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(OriginCheckFilter.class);
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final Set<String> extraAllowedOrigins;

    public OriginCheckFilter(Set<String> extraAllowedOrigins) {
        this.extraAllowedOrigins = extraAllowedOrigins;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SAFE_METHODS.contains(request.getMethod())
                || !request.getRequestURI().startsWith("/api/admin");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String source = request.getHeader("Origin");
        if (source == null || source.isBlank()) {
            source = request.getHeader("Referer");
        }
        if (source == null || source.isBlank() || isAllowed(source, request)) {
            chain.doFilter(request, response);
            return;
        }
        log.warn("Blocked cross-origin {} {} from origin '{}' (ip={})",
                request.getMethod(), request.getRequestURI(), source, request.getRemoteAddr());
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"error\":\"forbidden\",\"message\":\"Cross-origin request rejected\"}");
    }

    private boolean isAllowed(String source, HttpServletRequest request) {
        String origin = toOrigin(source);
        if (origin == null) {
            return false; // includes the literal "null" origin sent by sandboxed/file:// pages
        }
        String self = request.getScheme() + "://" + request.getHeader("Host");
        return origin.equalsIgnoreCase(self) || extraAllowedOrigins.contains(origin.toLowerCase());
    }

    private static String toOrigin(String value) {
        try {
            URI uri = URI.create(value.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            return uri.getScheme() + "://" + uri.getHost() + (uri.getPort() == -1 ? "" : ":" + uri.getPort());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
