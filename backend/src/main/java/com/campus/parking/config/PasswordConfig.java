package com.campus.parking.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Kept separate from SecurityConfig so AdminAuthService (which JwtAuthFilter
 * depends on, which SecurityConfig depends on) can get an encoder without
 * a circular bean reference.
 */
@Configuration
public class PasswordConfig {

    /** BCrypt, cost 12 (~250ms per hash) — slow enough to make offline guessing expensive. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
