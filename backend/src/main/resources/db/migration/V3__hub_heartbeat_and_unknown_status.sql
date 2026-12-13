-- Hub heartbeat: when each hub last posted a batch the server accepted.
-- NULL means not heard from since this column was added.
ALTER TABLE hardware_nodes
    ADD COLUMN last_seen_at DATETIME(6) NULL;

-- UNKNOWN: the spot is wired to a hub that has gone quiet (or not reported
-- since the server started), so its real occupancy can't be known.
ALTER TABLE parking_spots
    MODIFY COLUMN status ENUM('AVAILABLE','PENDING_ARRIVAL','OCCUPIED','UNKNOWN') NOT NULL;
