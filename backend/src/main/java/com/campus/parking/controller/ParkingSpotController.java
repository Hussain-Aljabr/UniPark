package com.campus.parking.controller;

import com.campus.parking.dto.SpotResponseDto;
import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.repository.ParkingLotRepository;
import com.campus.parking.repository.ParkingSpotRepository;
import com.campus.parking.security.JwtAuthFilter;
import com.campus.parking.service.ParkingService;
import com.campus.parking.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Driver-facing spot endpoints. Identity is only the anonymous device UUID
 * from the "Authorization: Bearer <device token>" header (see
 * JwtAuthFilter); no login and no personal data.
 */
@RestController
@RequestMapping("/api/spots")
public class ParkingSpotController {

    private final ParkingSpotRepository parkingSpotRepository;
    private final ParkingLotRepository parkingLotRepository;
    private final ParkingService parkingService;

    public ParkingSpotController(ParkingSpotRepository parkingSpotRepository,
                                 ParkingLotRepository parkingLotRepository,
                                 ParkingService parkingService) {
        this.parkingSpotRepository = parkingSpotRepository;
        this.parkingLotRepository = parkingLotRepository;
        this.parkingService = parkingService;
    }

    /** All spots, or one lot's with ?lotId=. The device token is optional and only sets "mine". */
    @GetMapping
    public List<SpotResponseDto> getSpots(@RequestParam(required = false) String lotId, HttpServletRequest request) {
        String deviceId = currentDeviceId(request);
        List<ParkingSpot> spots;
        if (lotId == null) {
            spots = parkingSpotRepository.findAll(Sort.by("parkingLot.lotId", "spotNum"));
        } else {
            if (!parkingLotRepository.existsById(lotId)) {
                throw ApiException.notFound("Unknown lot: " + lotId);
            }
            spots = parkingSpotRepository.findByParkingLot_LotIdOrderBySpotNumAsc(lotId);
        }
        return spots.stream()
                .map(spot -> new SpotResponseDto(spot, parkingService.isHeldBy(spot, deviceId)))
                .toList();
    }

    /** Reserve ("intent to park") an AVAILABLE spot for 5 minutes. */
    @PostMapping("/{lotId}/{spotNum}/intent")
    public SpotResponseDto claimIntentToPark(@PathVariable String lotId, @PathVariable Integer spotNum,
                                             HttpServletRequest request) {
        ParkingSpot spot = parkingService.requestIntentToPark(lotId, spotNum, requireDeviceId(request));
        return new SpotResponseDto(spot, true);
    }

    /** Give up your own reservation early. */
    @DeleteMapping("/{lotId}/{spotNum}/intent")
    public SpotResponseDto releaseIntentToPark(@PathVariable String lotId, @PathVariable Integer spotNum,
                                               HttpServletRequest request) {
        ParkingSpot spot = parkingService.releaseIntentToPark(lotId, spotNum, requireDeviceId(request));
        return new SpotResponseDto(spot, false);
    }

    static String currentDeviceId(HttpServletRequest request) {
        Object attr = request.getAttribute(JwtAuthFilter.DEVICE_ID_ATTR);
        return attr != null ? attr.toString() : null;
    }

    private static String requireDeviceId(HttpServletRequest request) {
        String deviceId = currentDeviceId(request);
        if (deviceId == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "device_token_required",
                    "Missing or invalid device token. Call POST /api/devices/register and send it as "
                            + "'Authorization: Bearer <token>'.");
        }
        return deviceId;
    }
}
