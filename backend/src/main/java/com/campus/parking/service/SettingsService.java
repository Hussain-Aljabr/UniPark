package com.campus.parking.service;

import com.campus.parking.entity.AppSettings;
import com.campus.parking.repository.AppSettingsRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * App-wide toggles, stored in the single app_settings row so they survive
 * restarts. Read on every reservation, so the row is cached in memory and
 * written through on change.
 */
@Service
public class SettingsService {

    public static final String ONE_SPOT_PER_DEVICE = "oneSpotPerDeviceEnforced";
    public static final String SHOW_LOT_ID = "showLotIdEnabled";
    public static final String FORCE_SPLASH = "forceSplashEnabled";

    private final AppSettingsRepository repository;
    private volatile Snapshot cached;

    private record Snapshot(boolean oneSpotPerDevice, boolean showLotId, boolean forceSplash) {
    }

    public SettingsService(AppSettingsRepository repository) {
        this.repository = repository;
    }

    public boolean isOneSpotPerDeviceEnforced() {
        return snapshot().oneSpotPerDevice();
    }

    /** The settings as the API returns them: {"oneSpotPerDeviceEnforced": true, ...}. */
    public Map<String, Boolean> asMap() {
        Snapshot s = snapshot();
        Map<String, Boolean> map = new LinkedHashMap<>();
        map.put(ONE_SPOT_PER_DEVICE, s.oneSpotPerDevice());
        map.put(SHOW_LOT_ID, s.showLotId());
        map.put(FORCE_SPLASH, s.forceSplash());
        return map;
    }

    /** Applies whichever of the three keys are present; null values are ignored. */
    @Transactional
    public synchronized Map<String, Boolean> update(Map<String, Boolean> changes) {
        AppSettings row = load();
        if (changes.get(ONE_SPOT_PER_DEVICE) != null) row.setOneSpotPerDeviceEnforced(changes.get(ONE_SPOT_PER_DEVICE));
        if (changes.get(SHOW_LOT_ID) != null) row.setShowLotIdEnabled(changes.get(SHOW_LOT_ID));
        if (changes.get(FORCE_SPLASH) != null) row.setForceSplashEnabled(changes.get(FORCE_SPLASH));
        repository.save(row);
        cached = toSnapshot(row);
        return asMap();
    }

    private Snapshot snapshot() {
        Snapshot s = cached;
        if (s == null) {
            s = toSnapshot(load());
            cached = s;
        }
        return s;
    }

    private AppSettings load() {
        return repository.findById(AppSettings.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("app_settings row 1 is missing - migration V2 not applied?"));
    }

    private static Snapshot toSnapshot(AppSettings row) {
        return new Snapshot(row.isOneSpotPerDeviceEnforced(), row.isShowLotIdEnabled(), row.isForceSplashEnabled());
    }
}
