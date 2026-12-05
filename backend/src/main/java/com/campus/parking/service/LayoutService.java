package com.campus.parking.service;

import com.campus.parking.dto.BuildingDto;
import com.campus.parking.dto.LotLayoutDto;
import com.campus.parking.dto.SidewalkDto;
import com.campus.parking.dto.SpotResponseDto;
import com.campus.parking.entity.ParkingLot;
import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.repository.BuildingRepository;
import com.campus.parking.repository.ParkingLotRepository;
import com.campus.parking.repository.ParkingSpotRepository;
import com.campus.parking.repository.SidewalkRepository;
import com.campus.parking.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Builds the one-call lot layout used by the driver map and the lot designer. */
@Service
public class LayoutService {

    private final ParkingLotRepository lotRepository;
    private final ParkingSpotRepository spotRepository;
    private final BuildingRepository buildingRepository;
    private final SidewalkRepository sidewalkRepository;
    private final ParkingService parkingService;

    public LayoutService(ParkingLotRepository lotRepository,
                         ParkingSpotRepository spotRepository,
                         BuildingRepository buildingRepository,
                         SidewalkRepository sidewalkRepository,
                         ParkingService parkingService) {
        this.lotRepository = lotRepository;
        this.spotRepository = spotRepository;
        this.buildingRepository = buildingRepository;
        this.sidewalkRepository = sidewalkRepository;
        this.parkingService = parkingService;
    }

    /** @param deviceId the caller's device, or null; only used to set each spot's "mine". */
    @Transactional(readOnly = true)
    public LotLayoutDto layout(String lotId, String deviceId) {
        ParkingLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Unknown lot: " + lotId));

        List<ParkingSpot> spots = spotRepository.findByParkingLot_LotIdOrderBySpotNumAsc(lotId);
        List<BuildingDto> buildings = buildingRepository.findByParkingLot_LotIdOrderByIdAsc(lotId)
                .stream().map(BuildingDto::of).toList();
        List<SidewalkDto> sidewalks = sidewalkRepository.findByParkingLot_LotIdOrderByIdAsc(lotId)
                .stream().map(SidewalkDto::of).toList();

        LayoutBounds bounds = new LayoutBounds();
        spots.forEach(s -> bounds.addRect(s.getX(), s.getY(), ParkingSpot.WIDTH, ParkingSpot.HEIGHT, s.getRotation()));
        buildings.forEach(b -> bounds.addRect(b.x(), b.y(), b.width(), b.height(), b.rotation()));
        sidewalks.forEach(w -> bounds.addSegment(w.x1(), w.y1(), w.x2(), w.y2(), w.width()));

        List<SpotResponseDto> spotDtos = spots.stream()
                .map(s -> new SpotResponseDto(s, parkingService.isHeldBy(s, deviceId)))
                .toList();

        // Touch the lazy campus so the lot serializes fully even if the
        // session is closed by then.
        lot.getCampus().getName();

        return new LotLayoutDto(lot,
                new LotLayoutDto.SpotSize(ParkingSpot.WIDTH, ParkingSpot.HEIGHT),
                spotDtos, buildings, sidewalks, bounds.toBounds());
    }
}
