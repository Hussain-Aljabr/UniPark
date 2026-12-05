package com.campus.parking.controller;

import com.campus.parking.service.SettingsService;
import com.campus.parking.web.ApiException;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.Set;

/**
 * App-wide settings. Reading is public (the driver dashboard needs them);
 * changing them needs an admin session.
 *
 * GET /api/admin/settings is kept, and public, for the pages written
 * before GET /api/settings existed.
 */
@RestController
public class SettingsController {

    private static final Set<String> KEYS = Set.of(
            SettingsService.ONE_SPOT_PER_DEVICE, SettingsService.SHOW_LOT_ID, SettingsService.FORCE_SPLASH);

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping({"/api/settings", "/api/admin/settings"})
    public Map<String, Boolean> getSettings() {
        return settingsService.asMap();
    }

    /** Partial update: send any subset of the three keys. */
    @PutMapping("/api/admin/settings")
    public Map<String, Boolean> updateSettings(@RequestBody Map<String, Boolean> req) {
        for (String key : req.keySet()) {
            if (!KEYS.contains(key)) {
                throw ApiException.badRequest("Unknown setting: " + key + ". Known: " + String.join(", ", KEYS));
            }
        }
        if (req.values().stream().allMatch(v -> v == null)) {
            throw ApiException.badRequest("Send at least one setting with a true/false value");
        }
        return settingsService.update(req);
    }
}
