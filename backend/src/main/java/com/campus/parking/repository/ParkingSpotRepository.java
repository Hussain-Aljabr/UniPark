package com.campus.parking.repository;

import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.entity.SpotStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * spotNum is only unique WITHIN a lot (two lots can both have a "spot 1"),
 * so every single-spot lookup is by lotId + spotNum, never spotNum alone.
 */
public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, Long> {

    // Hardware ingestion: nodeId + pin -> spot(s). Admin routes keep this
    // pair unique, but a list is returned so a duplicate left over from
    // before that rule can't crash a hub's whole batch.
    List<ParkingSpot> findByHardwareNode_NodeIdAndSensorPin(String nodeId, Integer sensorPin);

    // Scheduled expiry job in ParkingService.
    List<ParkingSpot> findByStatusAndHoldExpiresAtBefore(SpotStatus status, Instant cutoff);

    Optional<ParkingSpot> findByParkingLot_LotIdAndSpotNum(String lotId, Integer spotNum);
    boolean existsByParkingLot_LotIdAndSpotNum(String lotId, Integer spotNum);
    List<ParkingSpot> findByParkingLot_LotIdOrderBySpotNumAsc(String lotId);
    long countByParkingLot_LotId(String lotId);
    long countByHardwareNode_NodeId(String nodeId);

    @Query("SELECT COALESCE(MAX(s.spotNum), 0) FROM ParkingSpot s WHERE s.parkingLot.lotId = :lotId")
    int findMaxSpotNum(@Param("lotId") String lotId);

    /**
     * Loads a spot with a row lock (SELECT ... FOR UPDATE) for the rest of
     * the caller's transaction, so two devices reserving the same spot at
     * the same moment are serialized: the second one sees it already held.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM ParkingSpot s WHERE s.parkingLot.lotId = :lotId AND s.spotNum = :spotNum")
    Optional<ParkingSpot> findForUpdate(@Param("lotId") String lotId, @Param("spotNum") Integer spotNum);

    // One-spot-per-device check in requestIntentToPark.
    Optional<ParkingSpot> findFirstByHeldByDeviceIdAndStatus(String heldByDeviceId, SpotStatus status);

    // Lot deletion removes the lot's spots first (spots have no ON DELETE CASCADE).
    @Modifying
    @Query("DELETE FROM ParkingSpot s WHERE s.parkingLot.lotId = :lotId")
    int deleteAllInLot(@Param("lotId") String lotId);

    // StartupSpotReset: wipes every hold and every sensor-reported
    // OCCUPIED left over from before a restart. Hubs re-report real
    // occupancy within their resync interval (see ParkingHub.ino).
    @Modifying
    @Transactional
    @Query("UPDATE ParkingSpot s SET s.status = com.campus.parking.entity.SpotStatus.AVAILABLE, "
            + "s.heldByDeviceId = NULL, s.holdExpiresAt = NULL "
            + "WHERE s.status <> com.campus.parking.entity.SpotStatus.AVAILABLE")
    int resetAllToAvailable();
}
