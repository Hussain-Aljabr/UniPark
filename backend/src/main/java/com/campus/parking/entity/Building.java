package com.campus.parking.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

/**
 * A building outline on the canvas — a fixed rectangle, same positioning
 * pattern as ParkingSpot (x/y center, rotation in degrees) but with its
 * own width/height instead of ParkingSpot's fixed 50x90, since buildings
 * vary in size. Decorative only — not involved in the spot/sensor
 * domain at all.
 */
@Entity
@Table(name = "buildings")
public class Building {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lot_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE) // deleting a lot cleans up its buildings automatically
    private ParkingLot parkingLot;

    @Column(name = "x", nullable = false)
    private Double x;

    @Column(name = "y", nullable = false)
    private Double y;

    @Column(name = "width", nullable = false)
    private Double width;

    @Column(name = "height", nullable = false)
    private Double height;

    @Column(name = "rotation", nullable = false)
    private Double rotation = 0.0;

    protected Building() {
        // JPA
    }

    public Building(ParkingLot parkingLot, Double x, Double y, Double width, Double height, Double rotation) {
        this.parkingLot = parkingLot;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.rotation = rotation != null ? rotation : 0.0;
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

    public Double getWidth() {
        return width;
    }

    public void setWidth(Double width) {
        this.width = width;
    }

    public Double getHeight() {
        return height;
    }

    public void setHeight(Double height) {
        this.height = height;
    }

    public Double getRotation() {
        return rotation;
    }

    public void setRotation(Double rotation) {
        this.rotation = rotation;
    }
}
