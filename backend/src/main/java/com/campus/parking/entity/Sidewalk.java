package com.campus.parking.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A sidewalk/path segment on the canvas — a fixed line from (x1,y1) to
 * (x2,y2) plus a render width (its drawn thickness). A longer,
 * multi-segment path is just several Sidewalk rows, the same way a
 * multi-spot row on the canvas is just several ParkingSpot rows.
 * Decorative only — not involved in the spot/sensor domain at all.
 */
@Entity
@Table(name = "sidewalks")
public class Sidewalk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE) // deleting a lot cleans up its sidewalks automatically
    private ParkingLot parkingLot;

    @Column(name = "x1", nullable = false)
    private Double x1;

    @Column(name = "y1", nullable = false)
    private Double y1;

    @Column(name = "x2", nullable = false)
    private Double x2;

    @Column(name = "y2", nullable = false)
    private Double y2;

    @Column(name = "width", nullable = false)
    private Double width = 8.0;

    protected Sidewalk() {
        // JPA
    }

    public Sidewalk(ParkingLot parkingLot, Double x1, Double y1, Double x2, Double y2, Double width) {
        this.parkingLot = parkingLot;
        this.x1 = x1;
        this.y1 = y1;
        this.x2 = x2;
        this.y2 = y2;
        this.width = width != null ? width : 8.0;
    }

    public Long getId() {
        return id;
    }

    public ParkingLot getParkingLot() {
        return parkingLot;
    }

    public void setParkingLot(ParkingLot parkingLot) {
        this.parkingLot = parkingLot;
    }

    public Double getX1() {
        return x1;
    }

    public void setX1(Double x1) {
        this.x1 = x1;
    }

    public Double getY1() {
        return y1;
    }

    public void setY1(Double y1) {
        this.y1 = y1;
    }

    public Double getX2() {
        return x2;
    }

    public void setX2(Double x2) {
        this.x2 = x2;
    }

    public Double getY2() {
        return y2;
    }

    public void setY2(Double y2) {
        this.y2 = y2;
    }

    public Double getWidth() {
        return width;
    }

    public void setWidth(Double width) {
        this.width = width;
    }
}
