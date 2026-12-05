package com.campus.parking.security;

import com.campus.parking.entity.AdminUser;
import com.campus.parking.service.AdminAuthService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

/**
 * Resolves the two identities a request can carry:
 *
 * 1. Driver device — "Authorization: Bearer <device token>". If valid,
 *    the anonymous device UUID is stashed as a request attribute
 *    (DEVICE_ID_ATTR). Missing/invalid tokens are NOT rejected here; the
 *    endpoints that need a device check for a null attribute themselves.
 *
 * 2. Admin — the HttpOnly ADMIN_SESSION cookie. If the token is valid,
 *    not logged out, issued after the account's last password change, and
 *    the account still exists and is enabled, an authenticated
 *    AdminPrincipal is placed in the SecurityContext with ROLE_ADMIN (or
 *    ROLE_ADMIN_PENDING while a bootstrap password still has to be
 *    changed). SecurityConfig then decides what each role may reach.
 */
@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    public static final String DEVICE_ID_ATTR = "deviceId";

    private final JwtService jwtService;
    private final AdminSessionCookie adminSessionCookie;
    private final TokenRevocationService revocationService;
    private final AdminAuthService adminAuthService;

    @Autowired
    public JwtAuthFilter(JwtService jwtService,
                         AdminSessionCookie adminSessionCookie,
                         TokenRevocationService revocationService,
                         AdminAuthService adminAuthService) {
        this.jwtService = jwtService;
        this.adminSessionCookie = adminSessionCookie;
        this.revocationService = revocationService;
        this.adminAuthService = adminAuthService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring("Bearer ".length());
            String deviceId = jwtService.extractDeviceId(token);
            if (deviceId != null) {
                request.setAttribute(DEVICE_ID_ATTR, deviceId);
            }
        }

        String adminToken = adminSessionCookie.read(request);
        if (adminToken != null) {
            authenticateAdmin(adminToken);
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateAdmin(String token) {
        JwtService.AdminClaims claims = jwtService.parseAdminToken(token);
        if (claims == null || revocationService.isRevoked(claims.jti())
                || revocationService.issuedBeforeStartup(claims.issuedAt())) {
            return;
        }
        Optional<AdminUser> user = adminAuthService.findActive(claims.username());
        if (user.isEmpty()) {
            return;
        }
        // JWT iat has second precision, so compare at second precision too.
        if (claims.issuedAt().isBefore(user.get().getCredentialsChangedAt().truncatedTo(ChronoUnit.SECONDS))) {
            return;
        }

        boolean pending = user.get().isMustChangePassword();
        AdminPrincipal principal = new AdminPrincipal(user.get().getUsername(), claims.jti(),
                claims.expiresAt(), pending);
        String role = pending ? AdminPrincipal.ROLE_ADMIN_PENDING : AdminPrincipal.ROLE_ADMIN;

        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, List.of(new SimpleGrantedAuthority(role)));
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(auth);
        SecurityContextHolder.setContext(context);
    }
}
