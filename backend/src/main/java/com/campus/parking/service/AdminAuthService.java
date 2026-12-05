package com.campus.parking.service;

import com.campus.parking.entity.AdminUser;
import com.campus.parking.repository.AdminUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/**
 * Username/password verification for admin accounts.
 *
 * Security properties:
 * <ul>
 *   <li>Passwords are only ever compared against a BCrypt hash.</li>
 *   <li>Unknown usernames still run a BCrypt comparison (against a dummy
 *       hash) so response time doesn't reveal which usernames exist.</li>
 *   <li>Every failure — unknown user, wrong password, disabled, locked —
 *       surfaces to the caller as the same generic error.</li>
 *   <li>After {@code security.admin.max-failed-attempts} consecutive
 *       failures the account is locked for
 *       {@code security.admin.lockout-minutes}; a correct password does
 *       not unlock it early.</li>
 * </ul>
 */
@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);

    /** Matches the admin_users.username column length. */
    public static final int MAX_USERNAME_LENGTH = 64;
    public static final int MIN_PASSWORD_LENGTH = 12;
    /** BCrypt silently ignores input past 72 bytes, so refuse longer passwords instead of truncating. */
    public static final int MAX_PASSWORD_BYTES = 72;

    private final AdminUserRepository repository;
    private final PasswordEncoder passwordEncoder;
    private final int maxFailedAttempts;
    private final Duration lockoutDuration;
    private final String dummyHash;

    public AdminAuthService(AdminUserRepository repository,
                            PasswordEncoder passwordEncoder,
                            @Value("${security.admin.max-failed-attempts:5}") int maxFailedAttempts,
                            @Value("${security.admin.lockout-minutes:15}") long lockoutMinutes) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
        this.maxFailedAttempts = maxFailedAttempts;
        this.lockoutDuration = Duration.ofMinutes(lockoutMinutes);
        this.dummyHash = passwordEncoder.encode("timing-equalization-dummy-password");
    }

    public static String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Returns the account on success, empty on any failure. Never says why
     * to the caller; the reason is only logged server-side.
     */
    @Transactional(noRollbackFor = Exception.class)
    public Optional<AdminUser> authenticate(String rawUsername, String password, String clientIp) {
        String username = normalizeUsername(rawUsername);
        if (username.isEmpty() || username.length() > MAX_USERNAME_LENGTH
                || password == null || password.isEmpty()
                || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            passwordEncoder.matches("x", dummyHash);
            log.warn("Admin login rejected (malformed credentials) ip={}", clientIp);
            return Optional.empty();
        }

        Optional<AdminUser> found = repository.findByUsername(username);
        if (found.isEmpty()) {
            passwordEncoder.matches(password, dummyHash);
            log.warn("Admin login failed (unknown user) username='{}' ip={}", username, clientIp);
            return Optional.empty();
        }

        AdminUser user = found.get();
        Instant now = Instant.now();
        boolean passwordOk = passwordEncoder.matches(password, user.getPasswordHash());

        if (!user.isEnabled()) {
            log.warn("Admin login refused (account disabled) username='{}' ip={}", username, clientIp);
            return Optional.empty();
        }
        if (user.isLocked(now)) {
            log.warn("Admin login refused (account locked until {}) username='{}' ip={}",
                    user.getLockedUntil(), username, clientIp);
            return Optional.empty();
        }
        if (!passwordOk) {
            int failures = user.getFailedAttempts() + 1;
            user.setFailedAttempts(failures);
            if (failures >= maxFailedAttempts) {
                user.setLockedUntil(now.plus(lockoutDuration));
                user.setFailedAttempts(0);
                log.warn("Admin account '{}' LOCKED for {} after {} failed attempts (last ip={})",
                        username, lockoutDuration, failures, clientIp);
            } else {
                log.warn("Admin login failed (bad password {}/{}) username='{}' ip={}",
                        failures, maxFailedAttempts, username, clientIp);
            }
            repository.save(user);
            return Optional.empty();
        }

        user.setFailedAttempts(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(now);
        repository.save(user);
        log.info("Admin login succeeded username='{}' ip={}", username, clientIp);
        return Optional.of(user);
    }

    /** Loads an account for per-request token checks. */
    public Optional<AdminUser> findActive(String username) {
        return repository.findByUsername(normalizeUsername(username)).filter(AdminUser::isEnabled);
    }

    /**
     * Changes the password after re-verifying the current one. Bumps
     * credentialsChangedAt so every previously issued session for this
     * account stops working.
     *
     * @throws IllegalArgumentException with a user-presentable message
     */
    @Transactional
    public AdminUser changePassword(String username, String currentPassword, String newPassword) {
        AdminUser user = repository.findByUsername(normalizeUsername(username))
                .orElseThrow(() -> new IllegalArgumentException("Account not found"));
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("Current password is incorrect");
        }
        validateNewPassword(user.getUsername(), newPassword);
        if (passwordEncoder.matches(newPassword, user.getPasswordHash())) {
            throw new IllegalArgumentException("New password must be different from the current one");
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        user.setMustChangePassword(false);
        user.setCredentialsChangedAt(Instant.now());
        repository.save(user);
        log.info("Admin '{}' changed their password", user.getUsername());
        return user;
    }

    public static void validateNewPassword(String username, String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("Password must be at most " + MAX_PASSWORD_BYTES + " bytes");
        }
        if (password.isBlank()) {
            throw new IllegalArgumentException("Password cannot be only whitespace");
        }
        if (username != null && password.toLowerCase(Locale.ROOT).contains(normalizeUsername(username))) {
            throw new IllegalArgumentException("Password must not contain the username");
        }
    }
}
