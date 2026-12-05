package com.campus.parking.dto;

import java.util.List;

/**
 * Matches the batched JSON body sent by the ESP32 hub:
 * {
 *   "nodeId": "ESP-EAST-01",
 *   "macAddress": "AA:BB:CC:DD:EE:01",
 *   "updates": [
 *     { "pin": 9, "status": "OCCUPIED" },
 *     { "pin": 10, "status": "AVAILABLE" }
 *   ]
 * }
 *
 * nodeId is optional: a board may send only macAddress, and the ingestion
 * controller resolves it to the node registered with that MAC.
 *
 * nodeId is the stable, admin-assigned identity for a wiring location (it
 * doesn't change if the board is swapped); macAddress identifies the
 * physical board currently reporting under that nodeId, so the ingestion
 * controller can tell a legitimate hardware swap apart from an impostor
 * posting under someone else's nodeId.
 */
public class HardwareBatchPayload {

    private String nodeId;
    private String macAddress;
    private List<PinUpdate> updates;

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

    public List<PinUpdate> getUpdates() {
        return updates;
    }

    public void setUpdates(List<PinUpdate> updates) {
        this.updates = updates;
    }

    public static class PinUpdate {
        private Integer pin;
        private String status; // "AVAILABLE" or "OCCUPIED" — sensors never report PENDING_ARRIVAL

        public Integer getPin() {
            return pin;
        }

        public void setPin(Integer pin) {
            this.pin = pin;
        }

        public String getStatus() {
            return status;
        }

        public void setStatus(String status) {
            this.status = status;
        }
    }
}
