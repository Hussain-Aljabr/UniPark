package com.campus.parking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.*;

import java.time.Instant;

/**
 * Represents a physical ESP32 hub. Each hub multiplexes several HC-SR04
 * sensors and reports batched state changes for all spots wired to it.
 *
 * There is deliberately no spots collection here (or on ParkingLot): the
 * cascade it needed made deleting a hub silently delete every spot wired
 * to it. Deletion rules live in AdminController instead.
 */
@Entity
@Table(name = "hardware_nodes")
// This is a @ManyToOne(fetch = LAZY) target elsewhere (ParkingSpot.hardwareNode),
// so Jackson may be handed a Hibernate proxy subclass instead of a plain
// HardwareNode. Without this, it tries to serialize the proxy's own internal
// plumbing ("hibernateLazyInitializer"/"handler") and blows up with
// "No serializer found for ... ByteBuddyInterceptor" — no separate
// jackson-datatype-hibernate dependency needed for a fix this narrow.
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class HardwareNode {

    @Id
    @Column(name = "node_id", length = 64)
    private String nodeId; // e.g. "ESP-EAST-01"

    @Column(name = "mac_address", length = 32, unique = true)
    private String macAddress;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    // When the device was registered; the admin page lists the newest first.
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected HardwareNode() {
        // JPA
    }

    public HardwareNode(String nodeId, String macAddress, String ipAddress) {
        this.nodeId = nodeId;
        this.macAddress = macAddress;
        this.ipAddress = ipAddress;
        this.createdAt = Instant.now();
    }

    public String getNodeId() {
        return nodeId;
    }

    public void setNodeId(String nodeId) {
        this.nodeId = nodeId;
    }

    public String getMacAddress() {
        return macAddress;
    }

    public void setMacAddress(String macAddress) {
        this.macAddress = macAddress;
    }

    public String getIpAddress() {
        return ipAddress;
    }

    public void setIpAddress(String ipAddress) {
        this.ipAddress = ipAddress;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
