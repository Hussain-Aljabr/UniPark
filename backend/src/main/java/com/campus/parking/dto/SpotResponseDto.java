package com.campus.parking.dto;

import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.entity.SpotStatus;

import java.time.Instant;

/**
 * What the frontend actually needs per spot: no nested HardwareNode
 * entity, just free-form position/rotation, status, which lot it belongs
 * to (spotNum is only unique WITHIN a lot, not globally — see
 * ParkingSpot's class comment — so a multi-lot-aware client needs this
 * to tell two different lots' "spot 1" apart), and whether the
 * requesting device is the one currently holding it (drives the
 * dashboard's zoom/clamp-to-my-spot behavior).
 */
public class SpotResponseDto {

    // Stable key: survives renumbering. Display spotNum; key state by id.
    private Long id;
    private Integer spotNum;
    private String lotId;
    private SpotStatus status;
    private Double x;
    private Double y;
    private Double rotation;
    private boolean mine;
    // When the caller's own hold ends. Null unless mine is true, so one
    // device never learns anything about another device's reservation.
    private Instant holdExpiresAt;

    public SpotResponseDto() {
    }

    public SpotResponseDto(ParkingSpot spot, boolean mine) {
        this.id = spot.getId();
        this.spotNum = spot.getSpotNum();
        // .getLotId() on the (possibly lazy) ParkingLot just triggers a
        // normal load within the open request session and returns a
        // String — doesn't touch the proxy-serialization pitfalls handing
        // Jackson the ParkingLot object itself would.
        this.lotId = spot.getParkingLot().getLotId();
        this.status = spot.getStatus();
        this.x = spot.getX();
        this.y = spot.getY();
        this.rotation = spot.getRotation();
        this.mine = mine;
        this.holdExpiresAt = mine ? spot.getHoldExpiresAt() : null;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getSpotNum() {
        return spotNum;
    }

    public void setSpotNum(Integer spotNum) {
        this.spotNum = spotNum;
    }

    public String getLotId() {
        return lotId;
    }

    public void setLotId(String lotId) {
        this.lotId = lotId;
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

    public boolean isMine() {
        return mine;
    }

    public void setMine(boolean mine) {
        this.mine = mine;
    }

    public Instant getHoldExpiresAt() {
        return holdExpiresAt;
    }

    public void setHoldExpiresAt(Instant holdExpiresAt) {
        this.holdExpiresAt = holdExpiresAt;
    }
}
