-- When each device was registered, so the admin page can show the newest ones first.
-- Devices that already exist get the time this migration runs.
ALTER TABLE hardware_nodes
    ADD COLUMN created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6);
