package com.campus.parking.dto;

import com.campus.parking.entity.Building;

/**
 * A building outline: a width x height rectangle (canvas units) centered on
 * (x, y), rotated by rotation degrees around that center. Also the payload
 * of /topic/buildings.
 */
public record BuildingDto(Long id, String lotId, Double x, Double y, Double width, Double height, Double rotation) {

    public static BuildingDto of(Building b) {
        return new BuildingDto(b.getId(), b.getParkingLot().getLotId(), b.getX(), b.getY(),
                b.getWidth(), b.getHeight(), b.getRotation());
    }
}
