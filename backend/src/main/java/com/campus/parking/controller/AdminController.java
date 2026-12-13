package com.campus.parking.controller;

import com.campus.parking.dto.AdminLotRequest;
import com.campus.parking.dto.AdminNodeRequest;
import com.campus.parking.dto.AdminSpotRequest;
import com.campus.parking.dto.CampusRequest;
import com.campus.parking.dto.LayoutChangeMessage;
import com.campus.parking.entity.Campus;
import com.campus.parking.entity.HardwareNode;
import com.campus.parking.entity.ParkingLot;
import com.campus.parking.entity.ParkingSpot;
import com.campus.parking.entity.SpotStatus;
import com.campus.parking.repository.CampusRepository;
import com.campus.parking.repository.HardwareNodeRepository;
import com.campus.parking.repository.ParkingLotRepository;
import com.campus.parking.repository.ParkingSpotRepository;
import com.campus.parking.service.ParkingService;
import com.campus.parking.web.ApiException;
import com.campus.parking.web.Check;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Objects;

/**
 * Admin CRUD for campuses, lots, hardware nodes (hubs) and spots.
 *
 * Every route requires an admin session (ROLE_ADMIN via the HttpOnly cookie
 * from POST /api/admin/auth/login), enforced in SecurityConfig. Errors are
 * thrown as ApiException and rendered as {"error", "message"} JSON.
 *
 * Spots are identified by lotId + spotNum (spotNum is only unique within a
 * lot). Mutations broadcast on the WebSocket so open maps and designers
 * update in place: /topic/lots, /topic/lots/deleted, /topic/spots,
 * /topic/spots/deleted, and /topic/layout for hub changes.
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private static final int MAX_ID = 64;
    private static final int MAX_CAMPUS_ID = 32;
    private static final int MAX_NAME = 128;

    private final ParkingLotRepository lotRepository;
    private final HardwareNodeRepository nodeRepository;
    private final ParkingSpotRepository spotRepository;
    private final CampusRepository campusRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ParkingService parkingService;

    public AdminController(ParkingLotRepository lotRepository,
                           HardwareNodeRepository nodeRepository,
                           ParkingSpotRepository spotRepository,
                           CampusRepository campusRepository,
                           SimpMessagingTemplate messagingTemplate,
                           ParkingService parkingService) {
        this.lotRepository = lotRepository;
        this.nodeRepository = nodeRepository;
        this.spotRepository = spotRepository;
        this.campusRepository = campusRepository;
        this.messagingTemplate = messagingTemplate;
        this.parkingService = parkingService;
    }

    // ==================== Campuses ====================

    @PostMapping("/campuses")
    public Campus createCampus(@RequestBody CampusRequest req) {
        String id = Check.pathId(req.id(), "id", MAX_CAMPUS_ID);
        String name = Check.maxLength(Check.required(req.name(), "name").trim(), "name", MAX_NAME);
        if (campusRepository.existsById(id)) {
            throw ApiException.conflict("Campus " + id + " already exists");
        }
        return campusRepository.save(new Campus(id, name));
    }

    @PutMapping("/campuses/{id}")
    public Campus updateCampus(@PathVariable String id, @RequestBody CampusRequest req) {
        Campus campus = campusRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("Unknown campus: " + id));
        campus.setName(Check.maxLength(Check.required(req.name(), "name").trim(), "name", MAX_NAME));
        return campusRepository.save(campus);
    }

    @DeleteMapping("/campuses/{id}")
    public ResponseEntity<Void> deleteCampus(@PathVariable String id) {
        if (!campusRepository.existsById(id)) {
            throw ApiException.notFound("Unknown campus: " + id);
        }
        long lots = lotRepository.countByCampus_Id(id);
        if (lots > 0) {
            throw ApiException.conflict("Campus " + id + " still has " + lots + " lot(s). Move or delete them first.");
        }
        campusRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // ==================== Lots ====================

    @GetMapping("/lots")
    public List<ParkingLot> listLots() {
        return lotRepository.findAll(Sort.by("lotId"));
    }

    @PostMapping("/lots")
    public ParkingLot createLot(@RequestBody AdminLotRequest req) {
        String lotId = Check.pathId(req.getLotId(), "lotId", MAX_ID);
        Check.required(req.getEntranceLat(), "entranceLat");
        Check.required(req.getEntranceLng(), "entranceLng");
        Check.required(req.getCampusId(), "campusId");
        validateLotFields(req);
        if (lotRepository.existsById(lotId)) {
            throw ApiException.conflict("Lot " + lotId + " already exists");
        }

        ParkingLot lot = new ParkingLot(lotId, blankToNull(req.getName()), req.getEntranceLat(),
                req.getEntranceLng(), findCampusForBody(req.getCampusId()));
        if (req.getGridWidth() != null) lot.setGridWidth(req.getGridWidth());
        if (req.getGridHeight() != null) lot.setGridHeight(req.getGridHeight());

        ParkingLot saved = lotRepository.save(lot);
        parkingService.broadcastLotUpdate(saved);
        return saved;
    }

    @PutMapping("/lots/{lotId}")
    public ParkingLot updateLot(@PathVariable String lotId, @RequestBody AdminLotRequest req) {
        ParkingLot lot = findLot(lotId);
        validateLotFields(req);
        if (req.getName() != null) lot.setName(blankToNull(req.getName()));
        if (req.getEntranceLat() != null) lot.setEntranceLat(req.getEntranceLat());
        if (req.getEntranceLng() != null) lot.setEntranceLng(req.getEntranceLng());
        if (req.getGridWidth() != null) lot.setGridWidth(req.getGridWidth());
        if (req.getGridHeight() != null) lot.setGridHeight(req.getGridHeight());
        if (req.getCampusId() != null) lot.setCampus(findCampusForBody(req.getCampusId()));

        ParkingLot saved = lotRepository.save(lot);
        parkingService.broadcastLotUpdate(saved);
        return saved;
    }

    /**
     * Deletes the lot together with everything in it: its spots, buildings
     * and sidewalks. Clients drop the whole lot on /topic/lots/deleted.
     */
    @DeleteMapping("/lots/{lotId}")
    @Transactional
    public ResponseEntity<Void> deleteLot(@PathVariable String lotId) {
        ParkingLot lot = findLot(lotId);
        spotRepository.deleteAllInLot(lotId);
        lotRepository.delete(lot); // buildings and sidewalks go via ON DELETE CASCADE
        parkingService.broadcastLotDeleted(lotId);
        return ResponseEntity.noContent().build();
    }

    private void validateLotFields(AdminLotRequest req) {
        Check.maxLength(req.getName(), "name", MAX_NAME);
        Check.range(req.getEntranceLat(), "entranceLat", -90, 90);
        Check.range(req.getEntranceLng(), "entranceLng", -180, 180);
        Check.nonNegative(req.getGridWidth(), "gridWidth");
        Check.nonNegative(req.getGridHeight(), "gridHeight");
    }

    private Campus findCampusForBody(String campusId) {
        return campusRepository.findById(campusId)
                .orElseThrow(() -> ApiException.badRequest("Unknown campus: " + campusId));
    }

    // ==================== Hardware nodes ====================

    @GetMapping("/nodes")
    public List<HardwareNode> listNodes() {
        return nodeRepository.findAll(Sort.by("nodeId"));
    }

    /**
     * Registers a device by its MAC address (required). nodeId is optional:
     * when omitted it is derived from the MAC as "DEV-" + 12 hex digits, so an
     * admin can add a device by typing nothing but the MAC printed on it.
     */
    @PostMapping("/nodes")
    public HardwareNode createNode(@RequestBody AdminNodeRequest req) {
        if (req.getMacAddress() == null || req.getMacAddress().isBlank()) {
            throw ApiException.badRequest("macAddress is required, e.g. AA:BB:CC:DD:EE:01");
        }
        String mac = validMacOrNull(req.getMacAddress(), null);
        String requestedId = blankToNull(req.getNodeId());
        String nodeId = Check.pathId(requestedId != null ? requestedId
                : "DEV-" + HardwareIngestionController.normalizeMac(mac), "nodeId", MAX_ID);
        if (nodeRepository.existsById(nodeId)) {
            throw ApiException.conflict("Node " + nodeId + " already exists");
        }
        String ip = blankToNull(Check.maxLength(req.getIpAddress(), "ipAddress", 45));

        HardwareNode saved = nodeRepository.save(new HardwareNode(nodeId, mac, ip));
        broadcastLayoutChange();
        return saved;
    }

    /** macAddress / ipAddress: omitted or null = unchanged, "" = clear. */
    @PutMapping("/nodes/{nodeId}")
    public HardwareNode updateNode(@PathVariable String nodeId, @RequestBody AdminNodeRequest req) {
        HardwareNode node = nodeRepository.findById(nodeId)
                .orElseThrow(() -> ApiException.notFound("Unknown node: " + nodeId));
        if (req.getMacAddress() != null) node.setMacAddress(validMacOrNull(req.getMacAddress(), nodeId));
        if (req.getIpAddress() != null) node.setIpAddress(blankToNull(Check.maxLength(req.getIpAddress(), "ipAddress", 45)));

        HardwareNode saved = nodeRepository.save(node);
        broadcastLayoutChange();
        return saved;
    }

    @DeleteMapping("/nodes/{nodeId}")
    public ResponseEntity<Void> deleteNode(@PathVariable String nodeId) {
        if (!nodeRepository.existsById(nodeId)) {
            throw ApiException.notFound("Unknown node: " + nodeId);
        }
        long wired = spotRepository.countByHardwareNode_NodeId(nodeId);
        if (wired > 0) {
            throw ApiException.conflict("Node " + nodeId + " still has " + wired
                    + " spot(s) wired to it. Unwire or delete those spots first.");
        }
        nodeRepository.deleteById(nodeId);
        broadcastLayoutChange();
        return ResponseEntity.noContent().build();
    }

    /**
     * Blank -> null (no MAC registered). Otherwise it must be 12 hex digits
     * once separators are removed, and not already registered on another
     * node in any format (ingestion matches MACs that way).
     */
    private String validMacOrNull(String mac, String ownNodeId) {
        if (mac == null || mac.isBlank()) {
            return null;
        }
        String trimmed = Check.maxLength(mac.trim(), "macAddress", 32);
        String normalized = HardwareIngestionController.normalizeMac(trimmed);
        if (normalized.length() != 12 || !trimmed.matches("[0-9A-Fa-f:\\-]+")) {
            throw ApiException.badRequest("macAddress must be 12 hex digits, e.g. AA:BB:CC:DD:EE:01");
        }
        boolean takenElsewhere = nodeRepository.findByNormalizedMacAddress(normalized).stream()
                .anyMatch(n -> !n.getNodeId().equals(ownNodeId));
        if (takenElsewhere) {
            throw ApiException.conflict("macAddress " + trimmed + " is already registered on another node");
        }
        return trimmed;
    }

    private void broadcastLayoutChange() {
        messagingTemplate.convertAndSend("/topic/layout", new LayoutChangeMessage("REFRESH"));
    }

    // ==================== Spots ====================

    /** All spots, or only one lot's with ?lotId=. Full records, including wiring and hold. */
    @GetMapping("/spots")
    public List<ParkingSpot> listSpots(@RequestParam(required = false) String lotId) {
        if (lotId == null) {
            return spotRepository.findAll(Sort.by("parkingLot.lotId", "spotNum"));
        }
        findLot(lotId);
        return spotRepository.findByParkingLot_LotIdOrderBySpotNumAsc(lotId);
    }

    @PostMapping("/spots")
    public ParkingSpot createSpot(@RequestBody AdminSpotRequest req) {
        Check.required(req.getLotId(), "lotId");
        Check.finite(Check.required(req.getX(), "x"), "x");
        Check.finite(Check.required(req.getY(), "y"), "y");
        Check.finite(req.getRotation(), "rotation");
        Check.nonNegative(req.getSpotNum(), "spotNum");
        Check.nonNegative(req.getSensorPin(), "sensorPin");
        if ((req.getNodeId() == null) != (req.getSensorPin() == null)) {
            throw ApiException.badRequest("nodeId and sensorPin must be provided together, or both omitted");
        }

        ParkingLot lot = lotRepository.findById(req.getLotId())
                .orElseThrow(() -> ApiException.badRequest("Unknown lotId: " + req.getLotId()));

        Integer spotNum = req.getSpotNum() != null ? req.getSpotNum() : spotRepository.findMaxSpotNum(lot.getLotId()) + 1;
        if (spotRepository.existsByParkingLot_LotIdAndSpotNum(lot.getLotId(), spotNum)) {
            throw ApiException.conflict("Spot " + spotNum + " already exists in lot " + lot.getLotId());
        }

        HardwareNode node = req.getNodeId() != null ? findNodeForBody(req.getNodeId()) : null;
        if (node != null) {
            ensurePinFree(node, req.getSensorPin(), null);
        }

        ParkingSpot spot = new ParkingSpot(spotNum, node, lot, req.getSensorPin(), req.getX(), req.getY(), req.getRotation());
        if (req.getStatus() != null) {
            spot.setStatus(parseAdminStatus(req.getStatus()));
        }

        ParkingSpot saved = spotRepository.save(spot);
        parkingService.broadcastSpotUpdate(saved);
        return saved;
    }

    /**
     * Partial update: fields omitted or null are left unchanged. Send
     * spotNum to renumber. To unwire a spot from its hub use
     * DELETE /lots/{lotId}/spots/{spotNum}/hardware. Changing status (to
     * AVAILABLE or OCCUPIED) clears any driver's hold on the spot.
     */
    @PutMapping("/lots/{lotId}/spots/{spotNum}")
    @Transactional
    public ParkingSpot updateSpot(@PathVariable String lotId, @PathVariable Integer spotNum,
                                  @RequestBody AdminSpotRequest req) {
        ParkingSpot spot = findSpot(lotId, spotNum);
        Check.finite(req.getX(), "x");
        Check.finite(req.getY(), "y");
        Check.finite(req.getRotation(), "rotation");
        Check.nonNegative(req.getSpotNum(), "spotNum");
        Check.nonNegative(req.getSensorPin(), "sensorPin");

        Integer oldNum = spot.getSpotNum();
        boolean renumbered = req.getSpotNum() != null && !req.getSpotNum().equals(oldNum);
        if (renumbered) {
            if (spotRepository.existsByParkingLot_LotIdAndSpotNum(lotId, req.getSpotNum())) {
                throw ApiException.conflict("Spot " + req.getSpotNum() + " already exists in lot " + lotId);
            }
            spot.setSpotNum(req.getSpotNum());
        }

        if (req.getNodeId() != null) spot.setHardwareNode(findNodeForBody(req.getNodeId()));
        if (req.getSensorPin() != null) spot.setSensorPin(req.getSensorPin());
        if ((spot.getHardwareNode() == null) != (spot.getSensorPin() == null)) {
            throw ApiException.badRequest("A spot needs both nodeId and sensorPin, or neither");
        }
        if (spot.getHardwareNode() != null && (req.getNodeId() != null || req.getSensorPin() != null)) {
            ensurePinFree(spot.getHardwareNode(), spot.getSensorPin(), spot.getId());
        }

        if (req.getX() != null) spot.setX(req.getX());
        if (req.getY() != null) spot.setY(req.getY());
        if (req.getRotation() != null) spot.setRotation(req.getRotation());
        // Sending the current status back unchanged is a no-op (edit forms
        // echo it), so a driver's hold survives a position-only edit.
        if (req.getStatus() != null && !req.getStatus().equals(spot.getStatus().name())) {
            spot.setStatus(parseAdminStatus(req.getStatus()));
            spot.setHeldByDeviceId(null);
            spot.setHoldExpiresAt(null);
        }

        ParkingSpot saved = spotRepository.saveAndFlush(spot);
        // A renumber is one update carrying the old number, not a delete + create,
        // so clients keyed by id keep the same element.
        parkingService.broadcastSpotUpdate(saved, renumbered ? oldNum : null);
        return saved;
    }

    /** Unwires a spot from its hub (clears nodeId and sensorPin). */
    @DeleteMapping("/lots/{lotId}/spots/{spotNum}/hardware")
    public ParkingSpot unwireSpot(@PathVariable String lotId, @PathVariable Integer spotNum) {
        ParkingSpot spot = findSpot(lotId, spotNum);
        spot.setHardwareNode(null);
        spot.setSensorPin(null);
        ParkingSpot saved = spotRepository.save(spot);
        parkingService.broadcastSpotUpdate(saved);
        return saved;
    }

    @DeleteMapping("/lots/{lotId}/spots/{spotNum}")
    public ResponseEntity<Void> deleteSpot(@PathVariable String lotId, @PathVariable Integer spotNum) {
        ParkingSpot spot = findSpot(lotId, spotNum);
        spotRepository.delete(spot);
        parkingService.broadcastSpotDeleted(lotId, spotNum, spot.getId());
        return ResponseEntity.noContent().build();
    }

    /** Admins set occupancy by hand only as AVAILABLE or OCCUPIED; holds come from drivers. */
    private static SpotStatus parseAdminStatus(String status) {
        if (SpotStatus.AVAILABLE.name().equals(status)) return SpotStatus.AVAILABLE;
        if (SpotStatus.OCCUPIED.name().equals(status)) return SpotStatus.OCCUPIED;
        throw ApiException.badRequest("status must be AVAILABLE or OCCUPIED");
    }

    /** One sensor pin on a hub can only report for one spot. */
    private void ensurePinFree(HardwareNode node, Integer pin, Long ownSpotId) {
        for (ParkingSpot other : spotRepository.findByHardwareNode_NodeIdAndSensorPin(node.getNodeId(), pin)) {
            if (!Objects.equals(other.getId(), ownSpotId)) {
                throw ApiException.conflict("Pin " + pin + " on node " + node.getNodeId() + " is already wired to spot "
                        + other.getSpotNum() + " in lot " + other.getParkingLot().getLotId());
            }
        }
    }

    // ==================== Lookups ====================

    private ParkingLot findLot(String lotId) {
        return lotRepository.findById(lotId).orElseThrow(() -> ApiException.notFound("Unknown lot: " + lotId));
    }

    private ParkingSpot findSpot(String lotId, Integer spotNum) {
        return spotRepository.findByParkingLot_LotIdAndSpotNum(lotId, spotNum)
                .orElseThrow(() -> ApiException.notFound("Unknown spot: " + spotNum + " in lot " + lotId));
    }

    private HardwareNode findNodeForBody(String nodeId) {
        return nodeRepository.findById(nodeId)
                .orElseThrow(() -> ApiException.badRequest("Unknown nodeId: " + nodeId));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
