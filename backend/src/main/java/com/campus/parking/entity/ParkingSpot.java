package com.campus.parking.entity;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * A single physical parking spot, free-form positioned (not real GPS) for
 * the SVG dashboard and the canvas lot designer — x/y is the spot's
 * center in canvas world units, rotation in degrees. Drawn first via the
 * designer (a shape at a position), then optionally wired to a
 * HardwareNode + sensor pin afterward — so hardwareNode/sensorPin are
 * nullable; a spot with no hardware assigned yet just never receives
 * sensor updates.
 *
 * spotNum is the human-facing number painted on the spot (1, 2, ...) that only needs to be
 * unique WITHIN its lot — two different lots legitimately both have a
 * "spot 1". It is NOT the primary key (see {@code id}); the actual
 * uniqueness constraint is the composite (lot_id, spot_num) below.
 *
 * State precedence (highest authority first):
 *   1. Sensor-reported OCCUPIED always wins, regardless of any software hold
 *      or which device (if any) currently holds it — see the "Rogue Parker"
 *      handling in ParkingService.applySensorReading().
 *   2. PENDING_ARRIVAL is a software soft-lock with a TTL, tied to an
 *      anonymous device UUID rather than any user identity.
 *   3. AVAILABLE is the default/rest state.
 */
@Entity
@Table(name = "parking_spots",
        uniqueConstraints = @UniqueConstraint(name = "uq_parking_spots_lot_spot", columnNames = {"lot_id", "spot_num"}))
public class ParkingSpot {

    /**
     * Every spot is drawn as a WIDTH x HEIGHT rectangle (canvas units)
     * centered on (x, y) and rotated by {@code rotation} degrees around that
     * center. Sent to clients in the lot layout so they never hard-code it.
     */
    public static final double WIDTH = 50;
    public static final double HEIGHT = 90;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id; // surrogate PK: clients' stable key for a spot (survives renumbering); never shown to users

    @Column(name = "spot_num", nullable = false)
    private Integer spotNum; // unique within its lot, e.g. 1042 — see AdminController's number generator

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "node_id", nullable = true)
    private HardwareNode hardwareNode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    private ParkingLot parkingLot;

    @Column(name = "sensor_pin", nullable = true)
    private Integer sensorPin;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SpotStatus status = SpotStatus.AVAILABLE;

    // Free-form center position in canvas world units (not GPS, not a
    // grid cell index) plus rotation in degrees, both set by the canvas
    // lot designer.
    @Column(name = "x", nullable = false)
    private Double x;

    @Column(name = "y", nullable = false)
    private Double y;

    @Column(name = "rotation", nullable = false)
    private Double rotation = 0.0;

    // When the current PENDING_ARRIVAL hold expires. Null when not held.
    @Column(name = "hold_expires_at")
    private Instant holdExpiresAt;

    // Anonymous device UUID (from the device's JWT "sub" claim) that
    // currently holds this spot, if any. No PII — no student/user id.
    @Column(name = "held_by_device_id", length = 64)
    private String heldByDeviceId;

    protected ParkingSpot() {
        // JPA
    }

    /**
     * Creates a spot with hardware already wired. Used by seed data / the
     * admin panel's manual-entry form.
     */
    public ParkingSpot(Integer spotNum, HardwareNode hardwareNode, ParkingLot parkingLot,
                        Integer sensorPin, Double x, Double y, Double rotation) {
        this.spotNum = spotNum;
        this.hardwareNode = hardwareNode;
        this.parkingLot = parkingLot;
        this.sensorPin = sensorPin;
        this.x = x;
        this.y = y;
        this.rotation = rotation != null ? rotation : 0.0;
        this.status = SpotStatus.AVAILABLE;
    }

    /**
     * Creates a spot with just a position and no hardware yet — the shape
     * the canvas lot designer stamps down. Hardware gets wired in
     * afterward via the designer's hardware panel or the admin panel's
     * right-click edit.
     */
    public ParkingSpot(Integer spotNum, ParkingLot parkingLot, Double x, Double y, Double rotation) {
        this(spotNum, null, parkingLot, null, x, y, rotation);
    }

    public Long getId() {
        return id;
    }

    public Integer getSpotNum() {
        return spotNum;
    }

    public void setSpotNum(Integer spotNum) {
        this.spotNum = spotNum;
    }

    public HardwareNode getHardwareNode() {
        return hardwareNode;
    }

    public void setHardwareNode(HardwareNode hardwareNode) {
        this.hardwareNode = hardwareNode;
    }

    public ParkingLot getParkingLot() {
        return parkingLot;
    }

    public void setParkingLot(ParkingLot parkingLot) {
        this.parkingLot = parkingLot;
    }

    public Integer getSensorPin() {
        return sensorPin;
    }

    public void setSensorPin(Integer sensorPin) {
        this.sensorPin = sensorPin;
    }

    public SpotStatus getStatus() {
        return status;
    }

    public void setStatus(SpotStatus status) {
        this.status = status;
    }

    public Double getX() {
        return x;
    }

    public void setX(Double x) {
        this.x = x;
    }

    public Double getY() {
        return y;
    }

    public void setY(Double y) {
        this.y = y;
    }

    public Double getRotation() {
        return rotation;
    }

    public void setRotation(Double rotation) {
        this.rotation = rotation;
    }

    public Instant getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public void setHoldExpiresAt(Instant holdExpiresAt) {
        this.holdExpiresAt = holdExpiresAt;
    }

    public String getHeldByDeviceId() {
        return heldByDeviceId;
    }

    public void setHeldByDeviceId(String heldByDeviceId) {
        this.heldByDeviceId = heldByDeviceId;
    }
}
