package com.campus.parking.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-client-IP throttle for the admin login endpoint. Complements the
 * per-account lockout in AdminAuthService: the account lockout stops
 * guessing one account's password, this stops one client spraying
 * guesses across many usernames.
 *
 * Uses request.getRemoteAddr() only — X-Forwarded-For is client-controlled
 * and would let an attacker pick a fresh "IP" per request. If this is ever
 * deployed behind a reverse proxy, configure Tomcat's RemoteIpValve
 * (server.forward-headers-strategy=native) so getRemoteAddr() is the real
 * client and the proxy is trusted explicitly.
 */
@Service
public class LoginAttemptService {

    private final int maxFailuresPerWindow;
    private final Duration window;
    private final Map<String, Window> failuresByIp = new ConcurrentHashMap<>();

    public LoginAttemptService(@Value("${security.admin.ip-max-failures:20}") int maxFailuresPerWindow,
                               @Value("${security.admin.ip-window-minutes:15}") long windowMinutes) {
        this.maxFailuresPerWindow = maxFailuresPerWindow;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    /** True if this IP has used up its failed-login budget for the current window. */
    public boolean isBlocked(String ip) {
        Window w = failuresByIp.get(ip);
        return w != null && !w.expired(Instant.now()) && w.count >= maxFailuresPerWindow;
    }

    /** Seconds until the IP's window resets (for a Retry-After header). */
    public long retryAfterSeconds(String ip) {
        Window w = failuresByIp.get(ip);
        if (w == null) {
            return 0;
        }
        return Math.max(1, Duration.between(Instant.now(), w.start.plus(window)).getSeconds());
    }

    public void recordFailure(String ip) {
        Instant now = Instant.now();
        failuresByIp.compute(ip, (k, w) -> {
            if (w == null || w.expired(now)) {
                return new Window(now, 1);
            }
            return new Window(w.start, w.count + 1);
        });
    }

    public void recordSuccess(String ip) {
        failuresByIp.remove(ip);
    }

    @Scheduled(fixedDelay = 10 * 60 * 1000)
    public void purgeExpired() {
        Instant now = Instant.now();
        failuresByIp.values().removeIf(w -> w.expired(now));
    }

    private final class Window {
        final Instant start;
        final int count;

        Window(Instant start, int count) {
            this.start = start;
            this.count = count;
        }

        boolean expired(Instant now) {
            return now.isAfter(start.plus(window));
        }
    }
}
