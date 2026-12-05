package com.campus.parking.controller;

import com.campus.parking.dto.LotLayoutDto;
import com.campus.parking.entity.ParkingLot;
import com.campus.parking.repository.ParkingLotRepository;
import com.campus.parking.service.LayoutService;
import com.campus.parking.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public lot data: metadata (entrance coordinates for the mini-map) and the
 * full drawable layout of one lot.
 */
@RestController
@RequestMapping("/api/lots")
public class ParkingLotController {

    private final ParkingLotRepository parkingLotRepository;
    private final LayoutService layoutService;

    public ParkingLotController(ParkingLotRepository parkingLotRepository, LayoutService layoutService) {
        this.parkingLotRepository = parkingLotRepository;
        this.layoutService = layoutService;
    }

    @GetMapping
    public List<ParkingLot> getAllLots() {
        return parkingLotRepository.findAll(Sort.by("lotId"));
    }

    @GetMapping("/{lotId}")
    public ParkingLot getLot(@PathVariable String lotId) {
        return parkingLotRepository.findById(lotId)
                .orElseThrow(() -> ApiException.notFound("Unknown lot: " + lotId));
    }

    /**
     * Everything needed to draw the lot in one call: lot, spot size, spots
     * (with "mine" when a device token is sent), buildings, sidewalks and
     * their bounding box. Keep it current with the WebSocket topics.
     */
    @GetMapping("/{lotId}/layout")
    public LotLayoutDto getLayout(@PathVariable String lotId, HttpServletRequest request) {
        return layoutService.layout(lotId, ParkingSpotController.currentDeviceId(request));
    }
}
