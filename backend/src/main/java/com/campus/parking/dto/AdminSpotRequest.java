package com.campus.parking.dto;

public class AdminSpotRequest {
    private Integer spotNum;
    private String nodeId;
    private String lotId;
    private Integer sensorPin;
    private Double x;
    private Double y;
    private Double rotation;
    private String status; // optional on create; defaults to AVAILABLE

    public Integer getSpotNum() { return spotNum; }
    public void setSpotNum(Integer spotNum) { this.spotNum = spotNum; }

    public String getNodeId() { return nodeId; }
    public void setNodeId(String nodeId) { this.nodeId = nodeId; }

    public String getLotId() { return lotId; }
    public void setLotId(String lotId) { this.lotId = lotId; }

    public Integer getSensorPin() { return sensorPin; }
    public void setSensorPin(Integer sensorPin) { this.sensorPin = sensorPin; }

    public Double getX() { return x; }
    public void setX(Double x) { this.x = x; }

    public Double getY() { return y; }
    public void setY(Double y) { this.y = y; }

    public Double getRotation() { return rotation; }
    public void setRotation(Double rotation) { this.rotation = rotation; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
