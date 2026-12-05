package com.campus.parking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

/**
 * A physical parking lot / garage. Holds the macro-navigation entrance
 * point used by the HUD mini-map to route a driver from wherever they
 * are to the lot itself (turn-by-turn to the general area, not the spot).
 */
@Entity
@Table(name = "parking_lots")
// This is a @ManyToOne(fetch = LAZY) target elsewhere (ParkingSpot.parkingLot),
// so Jackson may be handed a Hibernate proxy subclass instead of a plain
// ParkingLot. Without this, it tries to serialize the proxy's own internal
// plumbing ("hibernateLazyInitializer"/"handler") and blows up with
// "No serializer found for ... ByteBuddyInterceptor" — no separate
// jackson-datatype-hibernate dependency needed for a fix this narrow.
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class ParkingLot {

    @Id
    @Column(name = "lot_id", length = 64)
    private String lotId; // e.g. "LOT-EAST"

    @Column(name = "name", length = 128)
    private String name;

    @Column(name = "entrance_lat", nullable = false)
    private Double entranceLat;

    @Column(name = "entrance_lng", nullable = false)
    private Double entranceLng;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "campus_id", nullable = false)
    private Campus campus;

    // Legacy fields from the old tile-grid designer. No longer read by
    // the free-form canvas designer or driver dashboard (which size their
    // SVG viewBox from the spots' own bounding box instead) — kept only
    // so existing rows don't need a migration.
    @Column(name = "grid_width")
    private Integer gridWidth = 20;

    @Column(name = "grid_height")
    private Integer gridHeight = 20;

    protected ParkingLot() {
        // JPA
    }

    public ParkingLot(String lotId, String name, Double entranceLat, Double entranceLng, Campus campus) {
        this.lotId = lotId;
        this.name = name;
        this.entranceLat = entranceLat;
        this.entranceLng = entranceLng;
        this.campus = campus;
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

    public Campus getCampus() {
        return campus;
    }

    public void setCampus(Campus campus) {
        this.campus = campus;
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
