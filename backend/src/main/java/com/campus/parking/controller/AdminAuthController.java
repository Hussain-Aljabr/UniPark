package com.campus.parking.controller;

import com.campus.parking.entity.AdminUser;
import com.campus.parking.security.AdminPrincipal;
import com.campus.parking.security.AdminSessionCookie;
import com.campus.parking.security.JwtService;
import com.campus.parking.security.LoginAttemptService;
import com.campus.parking.security.TokenRevocationService;
import com.campus.parking.service.AdminAuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Admin authentication API (used by /prototype/admin-login.html).
 *
 * POST /api/admin/auth/login     {username, password} -> sets ADMIN_SESSION cookie
 * POST /api/admin/auth/logout    revokes the current session, clears cookie
 * GET  /api/admin/auth/me        who is logged in + when the session expires
 * POST /api/admin/auth/password  {currentPassword, newPassword}
 *
 * The JWT itself is never put in a response body — it only travels in the
 * HttpOnly cookie, so page scripts can't read or leak it.
 */
@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {

    private static final String GENERIC_FAILURE = "Invalid username or password";

    private final AdminAuthService authService;
    private final JwtService jwtService;
    private final AdminSessionCookie sessionCookie;
    private final TokenRevocationService revocationService;
    private final LoginAttemptService loginAttemptService;

    public AdminAuthController(AdminAuthService authService,
                               JwtService jwtService,
                               AdminSessionCookie sessionCookie,
                               TokenRevocationService revocationService,
                               LoginAttemptService loginAttemptService) {
        this.authService = authService;
        this.jwtService = jwtService;
        this.sessionCookie = sessionCookie;
        this.revocationService = revocationService;
        this.loginAttemptService = loginAttemptService;
    }

    public record LoginRequest(String username, String password) {
    }

    public record ChangePasswordRequest(String currentPassword, String newPassword) {
    }

    public record SessionInfo(String username, Instant expiresAt, boolean mustChangePassword) {
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody(required = false) LoginRequest body, HttpServletRequest request) {
        String ip = request.getRemoteAddr();

        if (loginAttemptService.isBlocked(ip)) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                    .header(HttpHeaders.RETRY_AFTER, String.valueOf(loginAttemptService.retryAfterSeconds(ip)))
                    .body(error("too_many_attempts", "Too many failed login attempts. Try again later."));
        }

        Optional<AdminUser> user = body == null
                ? Optional.empty()
                : authService.authenticate(body.username(), body.password(), ip);

        if (user.isEmpty()) {
            loginAttemptService.recordFailure(ip);
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, sessionCookie.clear().toString())
                    .body(error("invalid_credentials", GENERIC_FAILURE));
        }

        loginAttemptService.recordSuccess(ip);
        JwtService.IssuedAdminToken issued = jwtService.issueAdminToken(user.get().getUsername());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        sessionCookie.create(issued.token(), jwtService.getAdminTokenValidity()).toString())
                .body(new SessionInfo(user.get().getUsername(), issued.expiresAt(), user.get().isMustChangePassword()));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@AuthenticationPrincipal AdminPrincipal principal) {
        if (principal != null) {
            revocationService.revoke(principal.jti(), principal.expiresAt());
        }
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, sessionCookie.clear().toString())
                .build();
    }

    @GetMapping("/me")
    public SessionInfo me(@AuthenticationPrincipal AdminPrincipal principal) {
        return new SessionInfo(principal.username(), principal.expiresAt(), principal.mustChangePassword());
    }

    @PostMapping("/password")
    public ResponseEntity<?> changePassword(@AuthenticationPrincipal AdminPrincipal principal,
                                            @RequestBody(required = false) ChangePasswordRequest body) {
        if (body == null) {
            return ResponseEntity.badRequest().body(error("bad_request", "currentPassword and newPassword are required"));
        }
        AdminUser updated;
        try {
            updated = authService.changePassword(principal.username(), body.currentPassword(), body.newPassword());
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(error("invalid_password", ex.getMessage()));
        }
        // The password change invalidated every existing session (including
        // this one), so hand back a fresh session for the current browser.
        revocationService.revoke(principal.jti(), principal.expiresAt());
        JwtService.IssuedAdminToken issued = jwtService.issueAdminToken(updated.getUsername());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE,
                        sessionCookie.create(issued.token(), jwtService.getAdminTokenValidity()).toString())
                .body(new SessionInfo(updated.getUsername(), issued.expiresAt(), false));
    }

    private static Map<String, String> error(String code, String message) {
        return Map.of("error", code, "message", message);
    }
}
