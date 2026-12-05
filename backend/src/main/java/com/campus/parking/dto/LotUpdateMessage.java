package com.campus.parking.dto;

import com.campus.parking.entity.ParkingLot;

/**
 * Broadcast to /topic/lots whenever a lot is created or its metadata
 * changes (name, entrance, grid size). Flat fields only — no nested
 * parkingSpots — so clients can patch their local lot record in place
 * without a full re-fetch.
 */
public class LotUpdateMessage {

    private String lotId;
    private String name;
    private Double entranceLat;
    private Double entranceLng;
    private String campusId;
    private Integer gridWidth;
    private Integer gridHeight;

    public LotUpdateMessage() {
    }

    public LotUpdateMessage(ParkingLot lot) {
        this.lotId = lot.getLotId();
        this.name = lot.getName();
        this.entranceLat = lot.getEntranceLat();
        this.entranceLng = lot.getEntranceLng();
        this.campusId = lot.getCampus() != null ? lot.getCampus().getId() : null;
        this.gridWidth = lot.getGridWidth();
        this.gridHeight = lot.getGridHeight();
    }

    public String getLotId() {
        return lotId;
    }

    public void setLotId(String lotId) {
        this.lotId = lotId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Double getEntranceLat() {
        return entranceLat;
    }

    public void setEntranceLat(Double entranceLat) {
        this.entranceLat = entranceLat;
    }

    public Double getEntranceLng() {
        return entranceLng;
    }

    public void setEntranceLng(Double entranceLng) {
        this.entranceLng = entranceLng;
    }

    public String getCampusId() {
        return campusId;
    }

    public void setCampusId(String campusId) {
        this.campusId = campusId;
    }

    public Integer getGridWidth() {
        return gridWidth;
    }

    public void setGridWidth(Integer gridWidth) {
        this.gridWidth = gridWidth;
    }

    public Integer getGridHeight() {
        return gridHeight;
    }

    public void setGridHeight(Integer gridHeight) {
        this.gridHeight = gridHeight;
    }
}
