package com.campus.parking.dto;

import com.campus.parking.entity.Sidewalk;

/**
 * A sidewalk segment from (x1, y1) to (x2, y2), drawn width canvas units
 * thick. Also the payload of /topic/sidewalks.
 */
public record SidewalkDto(Long id, String lotId, Double x1, Double y1, Double x2, Double y2, Double width) {

    public static SidewalkDto of(Sidewalk s) {
        return new SidewalkDto(s.getId(), s.getParkingLot().getLotId(), s.getX1(), s.getY1(),
                s.getX2(), s.getY2(), s.getWidth());
    }
}
