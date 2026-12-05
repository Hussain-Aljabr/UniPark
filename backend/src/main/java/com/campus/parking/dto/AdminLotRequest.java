package com.campus.parking.dto;

/**
 * Request body for admin lot create/update. No PII, no auth yet — see
 * the TODO in AdminController for locking this down before real use.
 */
public class AdminLotRequest {
    private String lotId;
    private String name;
    private Double entranceLat;
    private Double entranceLng;
    private String campusId;
    private Integer gridWidth;
    private Integer gridHeight;

    public String getLotId() { return lotId; }
    public void setLotId(String lotId) { this.lotId = lotId; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public Double getEntranceLat() { return entranceLat; }
    public void setEntranceLat(Double entranceLat) { this.entranceLat = entranceLat; }

    public Double getEntranceLng() { return entranceLng; }
    public void setEntranceLng(Double entranceLng) { this.entranceLng = entranceLng; }

    public String getCampusId() { return campusId; }
    public void setCampusId(String campusId) { this.campusId = campusId; }

    public Integer getGridWidth() { return gridWidth; }
    public void setGridWidth(Integer gridWidth) { this.gridWidth = gridWidth; }

    public Integer getGridHeight() { return gridHeight; }
    public void setGridHeight(Integer gridHeight) { this.gridHeight = gridHeight; }
}
