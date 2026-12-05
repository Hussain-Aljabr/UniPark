package com.campus.parking.config;

import com.campus.parking.security.AuthRequestSizeFilter;
import com.campus.parking.security.JwtAuthFilter;
import com.campus.parking.security.OriginCheckFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Route protection:
 *
 * <ul>
 *   <li><b>/api/admin/**</b> — admin session cookie with ROLE_ADMIN required
 *       (issued by POST /api/admin/auth/login). Two exceptions:
 *       the login endpoint itself, and GET /api/admin/settings, which the
 *       public driver dashboard reads (three non-sensitive UI booleans).</li>
 *   <li><b>/api/admin/auth/me|logout|password</b> — any logged-in admin,
 *       including one who still has to replace a bootstrap password
 *       (ROLE_ADMIN_PENDING); everything else under /api/admin refuses that
 *       role until the password is changed.</li>
 *   <li><b>/api/hardware/**</b> — public at this layer; enforces its own
 *       shared X-API-Key inside HardwareIngestionController.</li>
 *   <li><b>Driver routes</b> (/api/devices, /api/lots, /api/spots,
 *       /api/campuses, /api/settings, /ws), /actuator/health and static
 *       pages — public; drivers are anonymous device-JWT identities and
 *       controllers check the device attribute where one is needed.</li>
 * </ul>
 *
 * CORS: off unless security.allowed-origins (ALLOWED_ORIGINS) lists the
 * origins of a front end served elsewhere, e.g. a Vite dev server. Those
 * origins may call /api/** with credentials, so the admin cookie works
 * from them as long as they are the same site (localhost:5173 and
 * localhost:8080 are; the cookie is SameSite=Strict).
 *
 * Stateless: no HttpSession is ever created; the admin JWT in the
 * HttpOnly cookie is the whole session. Spring's CSRF token mechanism is
 * replaced by SameSite=Strict on the cookie plus OriginCheckFilter.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final Set<String> allowedOrigins;

    @Autowired
    public SecurityConfig(JwtAuthFilter jwtAuthFilter,
                          @Value("${security.allowed-origins:}") String allowedOrigins) {
        this.jwtAuthFilter = jwtAuthFilter;
        this.allowedOrigins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toLowerCase)
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .collect(Collectors.toUnmodifiableSet());
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .cors(Customizer.withDefaults())
            .csrf(csrf -> csrf.disable())
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .httpBasic(b -> b.disable())
            .formLogin(f -> f.disable())
            .logout(l -> l.disable())
            .headers(h -> h
                .frameOptions(f -> f.deny())
                .referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
                .permissionsPolicy(p -> p.policy("camera=(), microphone=(), payment=()")))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.POST, "/api/admin/auth/login").permitAll()
                .requestMatchers("/api/admin/auth/**").hasAnyRole("ADMIN", "ADMIN_PENDING")
                .requestMatchers(HttpMethod.GET, "/api/admin/settings").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .anyRequest().permitAll())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) ->
                        writeJsonError(res, HttpServletResponse.SC_UNAUTHORIZED, "unauthorized", "Admin login required"))
                .accessDeniedHandler((req, res, e) -> {
                    boolean pending = req.isUserInRole("ADMIN_PENDING");
                    writeJsonError(res, HttpServletResponse.SC_FORBIDDEN,
                            pending ? "password_change_required" : "forbidden",
                            pending ? "Change your password before using the admin panel" : "Not allowed");
                }))
            .addFilterBefore(new AuthRequestSizeFilter(), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(new OriginCheckFilter(allowedOrigins), UsernamePasswordAuthenticationFilter.class)
            .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    /** Used by .cors() above. No origins configured = no CORS headers = same-origin only. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        if (allowedOrigins.isEmpty()) {
            return source;
        }
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.copyOf(allowedOrigins));
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Authorization"));
        config.setExposedHeaders(List.of("Retry-After"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    /**
     * JwtAuthFilter is a @Component, which Spring Boot would otherwise also
     * register as a plain servlet filter outside the security chain.
     */
    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> reg = new FilterRegistrationBean<>(filter);
        reg.setEnabled(false);
        return reg;
    }

    private static void writeJsonError(HttpServletResponse res, int status, String code, String message)
            throws java.io.IOException {
        res.setStatus(status);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.getWriter().write("{\"error\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
