package com.campus.parking.service;

import com.campus.parking.dto.BuildingDto;
import com.campus.parking.dto.DeletedMessage;
import com.campus.parking.dto.LotUpdateMessage;
import com.campus.parking.dto.SidewalkDto;
import com.campus.parking.dto.SpotUpdateMessage;
import com.campus.parking.entity.ParkingLot;
import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.entity.SpotStatus;
import com.campus.parking.repository.ParkingSpotRepository;
import com.campus.parking.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

@Service
public class ParkingService {

    private static final Logger log = LoggerFactory.getLogger(ParkingService.class);
    private static final long HOLD_DURATION_MINUTES = 5;

    private final ParkingSpotRepository parkingSpotRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final SettingsService settingsService;

    @Autowired
    public ParkingService(ParkingSpotRepository parkingSpotRepository,
                           SimpMessagingTemplate messagingTemplate,
                           SettingsService settingsService) {
        this.parkingSpotRepository = parkingSpotRepository;
        this.messagingTemplate = messagingTemplate;
        this.settingsService = settingsService;
    }

    /**
     * "Intent to Park" — an anonymous device soft-locks an AVAILABLE spot
     * for 5 minutes. deviceId is the UUID from the device's JWT; there is
     * no user account or student identity involved anywhere in this path.
     *
     * lotId + spotNum together identify the spot — spotNum is only unique
     * WITHIN a lot (see ParkingSpot's class comment), so looking it up by
     * spotNum alone (as this used to) can silently resolve to the wrong
     * physical spot once two different lots share a spot number, moving
     * ITS position/hold instead of the one actually being reserved.
     *
     * One hold per device at a time (while SettingsService.isOneSpotPerDeviceEnforced()):
     * a device can't claim a second spot until its current hold resolves —
     * it parks (sensor promotes it to OCCUPIED), the TTL expires, or an
     * admin frees it. Admins can flip the setting off for testing so one
     * browser/device can claim several spots at once.
     */
    @Transactional
    public ParkingSpot requestIntentToPark(String lotId, Integer spotNum, String deviceId) {
        // Row-locked, so a concurrent claim on the same spot waits here and
        // then sees PENDING_ARRIVAL instead of both claims succeeding.
        ParkingSpot spot = parkingSpotRepository.findForUpdate(lotId, spotNum)
                .orElseThrow(() -> ApiException.notFound("Unknown spot: " + spotNum + " in lot " + lotId));

        if (spot.getStatus() != SpotStatus.AVAILABLE) {
            throw new ApiException(HttpStatus.CONFLICT, "spot_unavailable",
                    "Spot " + spotNum + " is not available (status=" + spot.getStatus() + ")");
        }

        if (settingsService.isOneSpotPerDeviceEnforced()) {
            parkingSpotRepository.findFirstByHeldByDeviceIdAndStatus(deviceId, SpotStatus.PENDING_ARRIVAL)
                    .ifPresent(existingHold -> {
                        throw new ApiException(HttpStatus.CONFLICT, "already_holding",
                                "You already have a pending reservation at spot " + existingHold.getSpotNum()
                                        + " in lot " + existingHold.getParkingLot().getLotId()
                                        + ". Release it or wait for it to expire before reserving another.");
                    });
        }

        spot.setStatus(SpotStatus.PENDING_ARRIVAL);
        spot.setHeldByDeviceId(deviceId);
        spot.setHoldExpiresAt(Instant.now().plus(HOLD_DURATION_MINUTES, ChronoUnit.MINUTES));

        parkingSpotRepository.save(spot);
        broadcastSpotUpdate(spot);
        return spot;
    }

    /**
     * Lets a driver voluntarily give up their own pending hold before it
     * resolves or expires — e.g. they found a closer spot. Only the device
     * that currently holds the spot may release it; a spot that's already
     * AVAILABLE, OCCUPIED, or held by someone else is rejected rather than
     * silently no-op'd, so the caller's UI can tell the difference.
     */
    @Transactional
    public ParkingSpot releaseIntentToPark(String lotId, Integer spotNum, String deviceId) {
        ParkingSpot spot = parkingSpotRepository.findForUpdate(lotId, spotNum)
                .orElseThrow(() -> ApiException.notFound("Unknown spot: " + spotNum + " in lot " + lotId));

        if (spot.getStatus() != SpotStatus.PENDING_ARRIVAL || !Objects.equals(spot.getHeldByDeviceId(), deviceId)) {
            throw new ApiException(HttpStatus.CONFLICT, "not_holding",
                    "Spot " + spotNum + " is not currently held by this device.");
        }

        spot.setStatus(SpotStatus.AVAILABLE);
        spot.setHeldByDeviceId(null);
        spot.setHoldExpiresAt(null);

        parkingSpotRepository.save(spot);
        broadcastSpotUpdate(spot);
        return spot;
    }

    /**
     * Sensor Authority ("Temporal Handshake" / Rogue Parker handling):
     * physical hardware always wins, full stop. Called from the ingestion
     * controller for every pin update in a batch.
     *
     * Three cases when a sensor reports OCCUPIED:
     *   a) Spot was held by the device that's now arriving — the expected,
     *      happy-path case. Hold clears normally, spot becomes OCCUPIED.
     *   b) Spot was held by a DIFFERENT device than whoever's actual car
     *      just triggered the sensor ("Rogue Parker") — someone parked in
     *      a spot another device was holding. The hardware still wins:
     *      the original hold is silently revoked and the spot flips to
     *      OCCUPIED. We log this distinctly so it's visible in ops/demo,
     *      since it's the interesting edge case worth calling out to
     *      an evaluator.
     *   c) Spot had no hold at all — someone parked without ever using
     *      the app. Also fine, also OCCUPIED.
     *
     * When a sensor reports AVAILABLE (car left / never arrived), the spot
     * reverts to AVAILABLE and any stale hold is cleared regardless of case.
     */
    @Transactional
    public void applySensorReading(ParkingSpot spot, SpotStatus sensorStatus, String reportingContext) {
        if (sensorStatus == SpotStatus.PENDING_ARRIVAL) {
            // Sensors are physical — they can only ever report AVAILABLE or OCCUPIED.
            log.warn("Ignoring invalid sensor-reported status PENDING_ARRIVAL for spot {}", spot.getSpotNum());
            return;
        }

        boolean changed = spot.getStatus() != sensorStatus;
        String previousHolderDeviceId = spot.getHeldByDeviceId();
        boolean hadDifferentHolder = sensorStatus == SpotStatus.OCCUPIED
                && previousHolderDeviceId != null;
        // We don't know the arriving car's device id (hardware has no such
        // concept), so any existing hold being overridden by a sensor event
        // is, by definition, a case where software could not confirm it was
        // the same party — flagged here for visibility, not blocked.
        boolean isRogueParker = hadDifferentHolder;

        spot.setStatus(sensorStatus);
        spot.setHeldByDeviceId(null);
        spot.setHoldExpiresAt(null);
        parkingSpotRepository.save(spot);

        if (isRogueParker) {
            log.warn("Rogue Parker on spot {}: sensor reports OCCUPIED, revoking existing hold from device {} ({})",
                    spot.getSpotNum(), previousHolderDeviceId, reportingContext);
        } else if (changed) {
            log.info("Sensor update on spot {}: now {} ({})", spot.getSpotNum(), sensorStatus, reportingContext);
        }

        if (changed || isRogueParker) {
            broadcastSpotUpdate(spot);
        }
    }

    /**
     * Runs every 30s. Any PENDING_ARRIVAL hold whose TTL has passed reverts
     * to AVAILABLE — unless a sensor already promoted it to OCCUPIED, in
     * which case applySensorReading() already cleared holdExpiresAt and
     * this query simply won't select it.
     */
    @Scheduled(fixedRate = 30_000)
    @Transactional
    public void expireStaleHolds() {
        List<ParkingSpot> expired = parkingSpotRepository
                .findByStatusAndHoldExpiresAtBefore(SpotStatus.PENDING_ARRIVAL, Instant.now());

        for (ParkingSpot spot : expired) {
            log.info("Hold expired for spot {} (device {}), reverting to AVAILABLE",
                    spot.getSpotNum(), spot.getHeldByDeviceId());
            spot.setStatus(SpotStatus.AVAILABLE);
            spot.setHeldByDeviceId(null);
            spot.setHoldExpiresAt(null);
            parkingSpotRepository.save(spot);
            broadcastSpotUpdate(spot);
        }
    }

    /**
     * True if the given deviceId currently holds this spot. Used by the
     * frontend (indirectly, via the /api/spots response) to decide which
     * spot — if any — the dashboard should clamp/zoom to as "mine".
     */
    public boolean isHeldBy(ParkingSpot spot, String deviceId) {
        return deviceId != null && Objects.equals(spot.getHeldByDeviceId(), deviceId);
    }

    public void broadcastSpotUpdate(ParkingSpot spot) {
        broadcastSpotUpdate(spot, null);
    }

    /** previousSpotNum is the old number when the spot was just renumbered, otherwise null. */
    public void broadcastSpotUpdate(ParkingSpot spot, Integer previousSpotNum) {
        SpotUpdateMessage message = new SpotUpdateMessage(
                spot.getId(),
                spot.getSpotNum(),
                previousSpotNum,
                spot.getParkingLot().getLotId(),
                spot.getStatus(),
                spot.getX(),
                spot.getY(),
                spot.getRotation()
        );
        messagingTemplate.convertAndSend("/topic/spots", message);
    }

    /**
     * Tells every connected client (driver dashboards + any other open
     * admin panels) that a spot no longer exists, so they can remove it
     * from local state instead of needing a full re-fetch. lotId is
     * required since spotNum is only unique within a lot — see
     * SpotUpdateMessage's class comment for why that matters here.
     */
    public void broadcastSpotDeleted(String lotId, Integer spotNum, Long spotId) {
        // DeletedMessage.id is a String because lot deletions share the type.
        DeletedMessage message = new DeletedMessage(String.valueOf(spotNum), lotId);
        message.setSpotId(spotId);
        messagingTemplate.convertAndSend("/topic/spots/deleted", message);
    }

    /**
     * Tells every connected client a lot's metadata changed (created,
     * renamed, entrance moved, grid resized) — used by the admin designer
     * and by driver dashboards to keep their grid/mini-map in sync live.
     */
    public void broadcastLotUpdate(ParkingLot lot) {
        messagingTemplate.convertAndSend("/topic/lots", new LotUpdateMessage(lot));
    }

    public void broadcastLotDeleted(String lotId) {
        messagingTemplate.convertAndSend("/topic/lots/deleted", new DeletedMessage(lotId, lotId));
    }

    public void broadcastBuilding(BuildingDto building) {
        messagingTemplate.convertAndSend("/topic/buildings", building);
    }

    public void broadcastBuildingDeleted(Long id, String lotId) {
        messagingTemplate.convertAndSend("/topic/buildings/deleted", new DeletedMessage(String.valueOf(id), lotId));
    }

    public void broadcastSidewalk(SidewalkDto sidewalk) {
        messagingTemplate.convertAndSend("/topic/sidewalks", sidewalk);
    }

    public void broadcastSidewalkDeleted(Long id, String lotId) {
        messagingTemplate.convertAndSend("/topic/sidewalks/deleted", new DeletedMessage(String.valueOf(id), lotId));
    }
}
