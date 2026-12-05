package com.campus.parking.config;

import com.campus.parking.repository.ParkingSpotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/**
 * Wipes spot state left over from before a restart: every PENDING_ARRIVAL
 * hold and every OCCUPIED reading goes back to AVAILABLE. Nothing from the
 * previous run is trusted. A spot that really is occupied comes back as soon
 * as its hub reports it again. Hubs send their full state on boot and every
 * FULL_RESYNC_INTERVAL_MS after that (see hardware/ParkingHub/ParkingHub.ino).
 *
 * Runs in afterSingletonsInstantiated(), which Spring calls before the
 * embedded web server starts accepting requests. So a hub POST that arrives
 * while the app is starting is never wiped by this reset; it is applied
 * after it. No WebSocket broadcast is needed, because no client is
 * connected yet.
 */
@Component
public class StartupSpotReset implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(StartupSpotReset.class);

    private final ParkingSpotRepository parkingSpotRepository;

    public StartupSpotReset(ParkingSpotRepository parkingSpotRepository) {
        this.parkingSpotRepository = parkingSpotRepository;
    }

    @Override
    public void afterSingletonsInstantiated() {
        int reset = parkingSpotRepository.resetAllToAvailable();
        log.info("Startup: reset {} spot(s) from before the restart to AVAILABLE "
                + "(holds cleared; occupancy waits for hubs to re-report)", reset);
    }
}
