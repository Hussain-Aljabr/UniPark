package com.campus.parking.entity;

import jakarta.persistence.*;

/**
 * App-wide toggles set from the admin panel. Always exactly one row
 * (id = 1), created by migration V2.
 */
@Entity
@Table(name = "app_settings")
public class AppSettings {

    public static final int SINGLETON_ID = 1;

    @Id
    @Column(name = "id")
    private Integer id;

    // A device can hold at most one PENDING_ARRIVAL spot at a time.
    // Turned off for testing so one browser can claim several spots.
    @Column(name = "one_spot_per_device_enforced", nullable = false)
    private boolean oneSpotPerDeviceEnforced = true;

    // The driver dashboard shows a lot's raw ID next to its name.
    @Column(name = "show_lot_id_enabled", nullable = false)
    private boolean showLotIdEnabled = true;

    // The splash screen shows on every page load instead of once per tab
    // session (kiosk/demo use).
    @Column(name = "force_splash_enabled", nullable = false)
    private boolean forceSplashEnabled = false;

    protected AppSettings() {
        // JPA
    }

    public Integer getId() { return id; }

    public boolean isOneSpotPerDeviceEnforced() { return oneSpotPerDeviceEnforced; }
    public void setOneSpotPerDeviceEnforced(boolean v) { this.oneSpotPerDeviceEnforced = v; }

    public boolean isShowLotIdEnabled() { return showLotIdEnabled; }
    public void setShowLotIdEnabled(boolean v) { this.showLotIdEnabled = v; }

    public boolean isForceSplashEnabled() { return forceSplashEnabled; }
    public void setForceSplashEnabled(boolean v) { this.forceSplashEnabled = v; }
}
