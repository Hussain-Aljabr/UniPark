package com.campus.parking.config;

import com.campus.parking.entity.AdminUser;
import com.campus.parking.repository.AdminUserRepository;
import com.campus.parking.security.AdminSessionCookie;
import com.campus.parking.security.JwtService;
import com.campus.parking.service.AdminAuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs once at startup:
 *
 * 1. Creates the first admin account if the admin_users table is empty.
 *    Username comes from security.admin.bootstrap-username (default
 *    "admin"); password from ADMIN_BOOTSTRAP_PASSWORD. If no password is
 *    configured, a random one is generated and printed to the log ONCE —
 *    and either way the account is flagged mustChangePassword, so the
 *    bootstrap secret stops working as soon as the admin first logs in
 *    and picks their own.
 *
 * 2. Checks for insecure settings (ephemeral JWT key, non-Secure admin
 *    cookie, placeholder hardware API key). With security.strict=true (the
 *    prod profile) any of them stops startup; otherwise each is logged as
 *    a warning.
 */
@Component
public class SecurityStartup implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SecurityStartup.class);
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AdminSessionCookie sessionCookie;
    private final String bootstrapUsername;
    private final String bootstrapPassword;
    private final String hardwareApiKey;
    private final boolean strict;

    public SecurityStartup(AdminUserRepository adminUserRepository,
                           PasswordEncoder passwordEncoder,
                           JwtService jwtService,
                           AdminSessionCookie sessionCookie,
                           @Value("${security.admin.bootstrap-username:admin}") String bootstrapUsername,
                           @Value("${security.admin.bootstrap-password:}") String bootstrapPassword,
                           @Value("${hardware.ingest.api-key:}") String hardwareApiKey,
                           @Value("${security.strict:false}") boolean strict) {
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.sessionCookie = sessionCookie;
        this.bootstrapUsername = bootstrapUsername;
        this.bootstrapPassword = bootstrapPassword;
        this.hardwareApiKey = hardwareApiKey;
        this.strict = strict;
    }

    @Override
    public void run(ApplicationArguments args) {
        checkInsecureSettings();
        bootstrapAdmin();
    }

    private void bootstrapAdmin() {
        if (adminUserRepository.count() > 0) {
            return;
        }
        String username = AdminAuthService.normalizeUsername(bootstrapUsername);
        if (username.isEmpty()) {
            username = "admin";
        }

        boolean generated = bootstrapPassword == null || bootstrapPassword.isBlank();
        String password = generated ? randomPassword(20) : bootstrapPassword;
        if (!generated) {
            AdminAuthService.validateNewPassword(username, password);
        }

        AdminUser admin = new AdminUser(username, passwordEncoder.encode(password));
        admin.setMustChangePassword(true);
        adminUserRepository.save(admin);

        if (generated) {
            log.warn("""

                    ============================================================
                     No admin accounts existed, so one was created:
                       username: {}
                       password: {}
                     This one-time password must be changed at first login
                     (http://localhost:8080/prototype/admin-login.html). Set
                     ADMIN_BOOTSTRAP_PASSWORD to choose it yourself instead.
                    ============================================================""", username, password);
        } else {
            log.warn("Created bootstrap admin '{}' from ADMIN_BOOTSTRAP_PASSWORD (must change at first login)", username);
        }
    }

    private void checkInsecureSettings() {
        List<String> problems = new ArrayList<>();
        if (jwtService.isEphemeralKey()) {
            problems.add("JWT_SECRET is not set - using a random signing key, so every device and admin "
                    + "token is invalidated on restart. Set JWT_SECRET (32+ chars).");
        }
        if (!sessionCookie.isSecure()) {
            problems.add("security.admin.cookie-secure=false - the admin session cookie is sent over plain "
                    + "HTTP. Only acceptable for localhost development.");
        }
        if (hardwareApiKey == null || hardwareApiKey.isBlank() || "change-me".equals(hardwareApiKey)
                || hardwareApiKey.length() < 16) {
            problems.add("HARDWARE_API_KEY is unset, the 'change-me' placeholder, or shorter than 16 chars. "
                    + "Set it to a long random value and flash the same value onto the ESP32 hubs.");
        }
        if (problems.isEmpty()) {
            return;
        }
        if (strict) {
            throw new IllegalStateException("Refusing to start with insecure settings (security.strict=true):\n - "
                    + String.join("\n - ", problems));
        }
        problems.forEach(p -> log.warn("SECURITY: {}", p));
    }

    private static String randomPassword(int length) {
        SecureRandom rnd = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(rnd.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
