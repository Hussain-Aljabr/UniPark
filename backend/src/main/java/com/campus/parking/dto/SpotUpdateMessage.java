package com.campus.parking.dto;

import com.campus.parking.entity.SpotStatus;

/**
 * Broadcast to /topic/spots whenever a spot's status changes, whether the
 * change came from a sensor or from a device's soft-lock. Also carries
 * position/rotation so a created/moved spot can be rendered without a
 * separate re-fetch. Free-form world coordinates, not GPS.
 *
 * Carries lotId because spotNum is only unique WITHIN a lot (see
 * ParkingSpot's class comment) — a client watching more than one lot's
 * worth of spot ids needs this to avoid applying an update meant for
 * "spot 1 in lot B" to its local "spot 1 in lot A".
 *
 * id is the spot's stable key (it survives renumbering). previousSpotNum
 * is set only when this update is a renumber: clients keyed by
 * lotId + spotNum drop the entry under the old number.
 */
public class SpotUpdateMessage {

    private Long id;
    private Integer spotNum;
    private Integer previousSpotNum;
    private String lotId;
    private SpotStatus status;
    private Double x;
    private Double y;
    private Double rotation;

    public SpotUpdateMessage() {
    }

    public SpotUpdateMessage(Long id, Integer spotNum, Integer previousSpotNum, String lotId,
                             SpotStatus status, Double x, Double y, Double rotation) {
        this.id = id;
        this.spotNum = spotNum;
        this.previousSpotNum = previousSpotNum;
        this.lotId = lotId;
        this.status = status;
        this.x = x;
        this.y = y;
        this.rotation = rotation;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Integer getPreviousSpotNum() {
        return previousSpotNum;
    }

    public void setPreviousSpotNum(Integer previousSpotNum) {
        this.previousSpotNum = previousSpotNum;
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
}
