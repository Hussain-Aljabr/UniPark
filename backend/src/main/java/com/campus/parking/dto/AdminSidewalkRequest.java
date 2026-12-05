package com.campus.parking.dto;

public class AdminSidewalkRequest {
    private String lotId;
    private Double x1;
    private Double y1;
    private Double x2;
    private Double y2;
    private Double width;

    public String getLotId() { return lotId; }
    public void setLotId(String lotId) { this.lotId = lotId; }

    public Double getX1() { return x1; }
    public void setX1(Double x1) { this.x1 = x1; }

    public Double getY1() { return y1; }
    public void setY1(Double y1) { this.y1 = y1; }

    public Double getX2() { return x2; }
    public void setX2(Double x2) { this.x2 = x2; }

    public Double getY2() { return y2; }
    public void setY2(Double y2) { this.y2 = y2; }

    public Double getWidth() { return width; }
    public void setWidth(Double width) { this.width = width; }
}
