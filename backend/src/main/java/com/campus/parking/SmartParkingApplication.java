package com.campus.parking;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;

// UserDetailsServiceAutoConfiguration is excluded because admin accounts live
// in the admin_users table (see AdminAuthService); without the exclusion Spring
// creates an unused in-memory "user" with a random password and logs it.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class SmartParkingApplication {
    public static void main(String[] args) {
        SpringApplication.run(SmartParkingApplication.class, args);
    }
}
