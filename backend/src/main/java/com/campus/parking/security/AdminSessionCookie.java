package com.campus.parking.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Builds/reads the admin session cookie.
 *
 * HttpOnly  — page JavaScript (and therefore any XSS) can't read the token.
 * SameSite=Strict — the browser won't attach it to cross-site requests (CSRF).
 * Path=/api/admin — only sent to admin API routes, never to public pages.
 * Secure — on by default; set security.admin.cookie-secure=false only for
 *          plain-http localhost development.
 */
@Component
public class AdminSessionCookie {

    public static final String NAME = "ADMIN_SESSION";
    private static final String PATH = "/api/admin";

    private final boolean secure;

    public AdminSessionCookie(@Value("${security.admin.cookie-secure:true}") boolean secure) {
        this.secure = secure;
    }

    public boolean isSecure() {
        return secure;
    }

    public ResponseCookie create(String token, Duration maxAge) {
        return ResponseCookie.from(NAME, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(maxAge)
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(NAME, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Strict")
                .path(PATH)
                .maxAge(0)
                .build();
    }

    public String read(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie c : cookies) {
            if (NAME.equals(c.getName())) {
                return c.getValue();
            }
        }
        return null;
    }
}
