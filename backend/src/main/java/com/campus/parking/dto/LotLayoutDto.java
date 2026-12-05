package com.campus.parking.dto;

import com.campus.parking.entity.ParkingLot;

import java.util.List;

/**
 * Everything needed to draw one lot, from GET /api/lots/{lotId}/layout.
 *
 * @param spotSize the fixed size every spot is drawn at
 * @param bounds   the tight box around every spot, building and sidewalk
 *                 (rotation included), or null when the lot is empty. Add
 *                 your own padding before using it as a viewBox.
 */
public record LotLayoutDto(ParkingLot lot,
                           SpotSize spotSize,
                           List<SpotResponseDto> spots,
                           List<BuildingDto> buildings,
                           List<SidewalkDto> sidewalks,
                           Bounds bounds) {

    public record SpotSize(double width, double height) {
    }
}
