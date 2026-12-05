package com.campus.parking.controller;

import com.campus.parking.dto.HardwareBatchPayload;
import com.campus.parking.entity.HardwareNode;
import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.entity.SpotStatus;
import com.campus.parking.repository.HardwareNodeRepository;
import com.campus.parking.repository.ParkingSpotRepository;
import com.campus.parking.service.ParkingService;
import com.campus.parking.web.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Receives batched state-change payloads from ESP32 hubs.
 *
 * Authentication: one shared X-API-Key (hardware.ingest.api-key) plus the
 * per-node macAddress check below. That stops anyone without the key from
 * posting, but a leaked key lets its holder report for any node whose MAC
 * they know. Per-device keys or mTLS would close that; rotate the key by
 * reflashing the hubs if it leaks.
 */
@RestController
@RequestMapping("/api/hardware")
public class HardwareIngestionController {

    private static final Logger log = LoggerFactory.getLogger(HardwareIngestionController.class);

    private final ParkingSpotRepository parkingSpotRepository;
    private final HardwareNodeRepository hardwareNodeRepository;
    private final ParkingService parkingService;

    @Value("${hardware.ingest.api-key}")
    private String expectedApiKey;

    @Autowired
    public HardwareIngestionController(ParkingSpotRepository parkingSpotRepository,
                                        HardwareNodeRepository hardwareNodeRepository,
                                        ParkingService parkingService) {
        this.parkingSpotRepository = parkingSpotRepository;
        this.hardwareNodeRepository = hardwareNodeRepository;
        this.parkingService = parkingService;
    }

    /** Response: {"applied": n, "unresolved": m}. Errors use the standard {"error", "message"} body. */
    @PostMapping("/ingest")
    public Map<String, Integer> ingestBatch(@RequestHeader(value = "X-API-Key", required = false) String apiKey,
                                          @RequestBody HardwareBatchPayload payload,
                                          HttpServletRequest request) {
        if (!constantTimeEquals(apiKey, expectedApiKey)) {
            log.warn("Rejected ingest batch: missing/invalid X-API-Key (nodeId={}, macAddress={})",
                    payload.getNodeId(), payload.getMacAddress());
            throw new ApiException(HttpStatus.UNAUTHORIZED, "invalid_api_key", "Missing or invalid X-API-Key");
        }

        boolean hasNodeId = payload.getNodeId() != null && !payload.getNodeId().isBlank();
        String reportedMac = normalizeMac(payload.getMacAddress());

        if ((!hasNodeId && reportedMac.isEmpty()) || payload.getUpdates() == null) {
            throw ApiException.badRequest("Payload requires macAddress (or nodeId) and updates[]");
        }

        HardwareNode node;
        if (hasNodeId) {
            Optional<HardwareNode> nodeOpt = hardwareNodeRepository.findById(payload.getNodeId());
            if (nodeOpt.isEmpty()) {
                log.warn("Ingest batch from unknown nodeId={}", payload.getNodeId());
                throw ApiException.badRequest("Unknown nodeId: " + payload.getNodeId());
            }
            node = nodeOpt.get();

            String registeredMac = normalizeMac(node.getMacAddress());
            if (!registeredMac.isEmpty() && !registeredMac.equals(reportedMac)) {
                log.warn("Rejected batch for nodeId={}: macAddress {} does not match registered {}. "
                                + "If this hardware was intentionally replaced, update the node's macAddress in the admin panel.",
                        payload.getNodeId(), payload.getMacAddress(), node.getMacAddress());
                throw new ApiException(HttpStatus.FORBIDDEN, "mac_mismatch",
                        "macAddress does not match the hardware registered for nodeId " + payload.getNodeId());
            }
        } else {
            // No nodeId sent: the board identifies itself by macAddress alone, so
            // resolve it to whichever node an admin registered that MAC against.
            List<HardwareNode> matches = hardwareNodeRepository.findByNormalizedMacAddress(reportedMac);
            if (matches.isEmpty()) {
                log.warn("Ingest batch from unregistered macAddress={}", payload.getMacAddress());
                throw ApiException.badRequest("Unknown macAddress: " + payload.getMacAddress());
            }
            if (matches.size() > 1) {
                log.warn("Rejected batch: macAddress {} is registered on {} nodes", payload.getMacAddress(), matches.size());
                throw ApiException.conflict("macAddress " + payload.getMacAddress() + " is registered on more than one node");
            }
            node = matches.get(0);
        }

        String nodeId = node.getNodeId();

        // Record where this board is currently posting from. Only written when
        // it changes, so a board polling every second isn't a DB write each time.
        String remoteIp = request.getRemoteAddr();
        if (remoteIp != null && !remoteIp.equals(node.getIpAddress())) {
            log.info("Node {} ipAddress {} -> {}", nodeId, node.getIpAddress(), remoteIp);
            node.setIpAddress(remoteIp);
            hardwareNodeRepository.save(node);
        }

        List<String> unresolved = new ArrayList<>();
        int applied = 0;

        for (HardwareBatchPayload.PinUpdate update : payload.getUpdates()) {
            if (update == null) {
                unresolved.add("empty entry");
                continue;
            }
            List<ParkingSpot> spots = update.getPin() == null ? List.of()
                    : parkingSpotRepository.findByHardwareNode_NodeIdAndSensorPin(nodeId, update.getPin());

            if (spots.isEmpty()) {
                log.warn("No spot mapped for nodeId={} pin={}", nodeId, update.getPin());
                unresolved.add("pin " + update.getPin());
                continue;
            }

            SpotStatus sensorStatus;
            try {
                sensorStatus = SpotStatus.valueOf(String.valueOf(update.getStatus()));
            } catch (IllegalArgumentException ex) {
                log.warn("Invalid status '{}' from node {} pin {}", update.getStatus(), nodeId, update.getPin());
                unresolved.add("pin " + update.getPin() + " (bad status)");
                continue;
            }

            if (spots.size() > 1) {
                log.warn("Pin {} on node {} is wired to {} spots; applying the reading to all of them. "
                        + "Rewire them in the admin panel.", update.getPin(), nodeId, spots.size());
            }
            // Sensor Authority: hardware always overrides software holds.
            for (ParkingSpot spot : spots) {
                parkingService.applySensorReading(spot, sensorStatus, "node=" + nodeId + " pin=" + update.getPin());
            }
            applied++;
        }

        if (!unresolved.isEmpty()) {
            log.warn("Batch from {} had {} unresolved updates: {}", nodeId, unresolved.size(), unresolved);
        }

        Map<String, Integer> result = new LinkedHashMap<>();
        result.put("applied", applied);
        result.put("unresolved", unresolved.size());
        return result;
    }

    // Uppercases and strips separators so "AA:BB:CC:DD:EE:01", "aa-bb-cc-dd-ee-01"
    // and "AABBCCDDEE01" all compare equal. Null/blank becomes "" (treated as
    // "not yet registered" — no check enforced until an admin sets one).
    static String normalizeMac(String mac) {
        return mac == null ? "" : mac.replaceAll("[^0-9A-Fa-f]", "").toUpperCase();
    }

    private static boolean constantTimeEquals(String provided, String expected) {
        if (provided == null || expected == null) {
            return false;
        }
        return MessageDigest.isEqual(
                provided.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8));
    }
}
