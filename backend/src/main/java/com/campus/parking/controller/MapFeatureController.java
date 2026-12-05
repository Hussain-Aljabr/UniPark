package com.campus.parking.controller;

import com.campus.parking.dto.AdminBuildingRequest;
import com.campus.parking.dto.AdminSidewalkRequest;
import com.campus.parking.dto.BuildingDto;
import com.campus.parking.dto.SidewalkDto;
import com.campus.parking.entity.Building;
import com.campus.parking.entity.ParkingLot;
import com.campus.parking.entity.Sidewalk;
import com.campus.parking.repository.BuildingRepository;
import com.campus.parking.repository.ParkingLotRepository;
import com.campus.parking.repository.SidewalkRepository;
import com.campus.parking.service.ParkingService;
import com.campus.parking.web.ApiException;
import com.campus.parking.web.Check;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Admin CRUD for map decorations: buildings (rotated rectangles) and
 * sidewalks (thick line segments), both in the same canvas units as spots.
 * A multi-segment path is several sidewalk rows.
 *
 * ids are global surrogate keys, so these routes aren't nested under
 * /lots/{lotId}. A feature can't move to another lot; delete and recreate
 * it instead. Changes are broadcast on /topic/buildings(/deleted) and
 * /topic/sidewalks(/deleted). Drivers read them through the public
 * GET /api/lots/{lotId}/layout.
 */
@RestController
@RequestMapping("/api/admin")
public class MapFeatureController {

    private final BuildingRepository buildingRepository;
    private final SidewalkRepository sidewalkRepository;
    private final ParkingLotRepository lotRepository;
    private final ParkingService parkingService;

    public MapFeatureController(BuildingRepository buildingRepository,
                                SidewalkRepository sidewalkRepository,
                                ParkingLotRepository lotRepository,
                                ParkingService parkingService) {
        this.buildingRepository = buildingRepository;
        this.sidewalkRepository = sidewalkRepository;
        this.lotRepository = lotRepository;
        this.parkingService = parkingService;
    }

    // ==================== Buildings ====================

    @GetMapping("/buildings")
    public List<BuildingDto> listBuildings(@RequestParam(required = false) String lotId) {
        List<Building> rows;
        if (lotId == null) {
            rows = buildingRepository.findAll(Sort.by("id"));
        } else {
            requireLot(lotId);
            rows = buildingRepository.findByParkingLot_LotIdOrderByIdAsc(lotId);
        }
        return rows.stream().map(BuildingDto::of).toList();
    }

    @PostMapping("/buildings")
    public BuildingDto createBuilding(@RequestBody AdminBuildingRequest req) {
        ParkingLot lot = lotForBody(req.getLotId());
        Check.finite(Check.required(req.getX(), "x"), "x");
        Check.finite(Check.required(req.getY(), "y"), "y");
        Check.positive(Check.required(req.getWidth(), "width"), "width");
        Check.positive(Check.required(req.getHeight(), "height"), "height");
        Check.finite(req.getRotation(), "rotation");

        Building saved = buildingRepository.save(
                new Building(lot, req.getX(), req.getY(), req.getWidth(), req.getHeight(), req.getRotation()));
        BuildingDto dto = BuildingDto.of(saved);
        parkingService.broadcastBuilding(dto);
        return dto;
    }

    /** Partial update of x, y, width, height, rotation. lotId is ignored. */
    @PutMapping("/buildings/{id}")
    public BuildingDto updateBuilding(@PathVariable Long id, @RequestBody AdminBuildingRequest req) {
        Building building = buildingRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Unknown building: " + id));
        Check.finite(req.getX(), "x");
        Check.finite(req.getY(), "y");
        Check.positive(req.getWidth(), "width");
        Check.positive(req.getHeight(), "height");
        Check.finite(req.getRotation(), "rotation");
        if (req.getX() != null) building.setX(req.getX());
        if (req.getY() != null) building.setY(req.getY());
        if (req.getWidth() != null) building.setWidth(req.getWidth());
        if (req.getHeight() != null) building.setHeight(req.getHeight());
        if (req.getRotation() != null) building.setRotation(req.getRotation());

        BuildingDto dto = BuildingDto.of(buildingRepository.save(building));
        parkingService.broadcastBuilding(dto);
        return dto;
    }

    @DeleteMapping("/buildings/{id}")
    public ResponseEntity<Void> deleteBuilding(@PathVariable Long id) {
        Building building = buildingRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Unknown building: " + id));
        String lotId = building.getParkingLot().getLotId();
        buildingRepository.delete(building);
        parkingService.broadcastBuildingDeleted(id, lotId);
        return ResponseEntity.noContent().build();
    }

    // ==================== Sidewalks ====================

    @GetMapping("/sidewalks")
    public List<SidewalkDto> listSidewalks(@RequestParam(required = false) String lotId) {
        List<Sidewalk> rows;
        if (lotId == null) {
            rows = sidewalkRepository.findAll(Sort.by("id"));
        } else {
            requireLot(lotId);
            rows = sidewalkRepository.findByParkingLot_LotIdOrderByIdAsc(lotId);
        }
        return rows.stream().map(SidewalkDto::of).toList();
    }

    @PostMapping("/sidewalks")
    public SidewalkDto createSidewalk(@RequestBody AdminSidewalkRequest req) {
        ParkingLot lot = lotForBody(req.getLotId());
        Check.finite(Check.required(req.getX1(), "x1"), "x1");
        Check.finite(Check.required(req.getY1(), "y1"), "y1");
        Check.finite(Check.required(req.getX2(), "x2"), "x2");
        Check.finite(Check.required(req.getY2(), "y2"), "y2");
        Check.positive(req.getWidth(), "width");

        Sidewalk saved = sidewalkRepository.save(
                new Sidewalk(lot, req.getX1(), req.getY1(), req.getX2(), req.getY2(), req.getWidth()));
        SidewalkDto dto = SidewalkDto.of(saved);
        parkingService.broadcastSidewalk(dto);
        return dto;
    }

    /** Partial update of x1, y1, x2, y2, width. lotId is ignored. */
    @PutMapping("/sidewalks/{id}")
    public SidewalkDto updateSidewalk(@PathVariable Long id, @RequestBody AdminSidewalkRequest req) {
        Sidewalk sidewalk = sidewalkRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Unknown sidewalk: " + id));
        Check.finite(req.getX1(), "x1");
        Check.finite(req.getY1(), "y1");
        Check.finite(req.getX2(), "x2");
        Check.finite(req.getY2(), "y2");
        Check.positive(req.getWidth(), "width");
        if (req.getX1() != null) sidewalk.setX1(req.getX1());
        if (req.getY1() != null) sidewalk.setY1(req.getY1());
        if (req.getX2() != null) sidewalk.setX2(req.getX2());
        if (req.getY2() != null) sidewalk.setY2(req.getY2());
        if (req.getWidth() != null) sidewalk.setWidth(req.getWidth());

        SidewalkDto dto = SidewalkDto.of(sidewalkRepository.save(sidewalk));
        parkingService.broadcastSidewalk(dto);
        return dto;
    }

    @DeleteMapping("/sidewalks/{id}")
    public ResponseEntity<Void> deleteSidewalk(@PathVariable Long id) {
        Sidewalk sidewalk = sidewalkRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Unknown sidewalk: " + id));
        String lotId = sidewalk.getParkingLot().getLotId();
        sidewalkRepository.delete(sidewalk);
        parkingService.broadcastSidewalkDeleted(id, lotId);
        return ResponseEntity.noContent().build();
    }

    // ==================== Lookups ====================

    private void requireLot(String lotId) {
        if (!lotRepository.existsById(lotId)) {
            throw ApiException.notFound("Unknown lot: " + lotId);
        }
    }

    private ParkingLot lotForBody(String lotId) {
        Check.required(lotId, "lotId");
        return lotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.badRequest("Unknown lotId: " + lotId));
    }
}
