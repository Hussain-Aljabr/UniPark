package com.campus.parking.controller;

import com.campus.parking.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Issues anonymous device identities. Called once by the frontend, the
 * first time it loads with no token in localStorage. No login, no
 * student id, no personal data of any kind is collected or required.
 */
@RestController
@RequestMapping("/api/devices")
public class DeviceAuthController {

    private final JwtService jwtService;

    @Autowired
    public DeviceAuthController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    public DeviceAuthResponse register() {
        JwtService.IssuedToken issued = jwtService.issueDeviceToken();
        return new DeviceAuthResponse(issued.deviceId(), issued.token());
    }

    public record DeviceAuthResponse(String deviceId, String token) {
    }
}
