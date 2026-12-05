-- Optional sample lot for local development: LOT-EAST with one hub
-- (ESP-EAST-01, pins 9-12 as in hardware/ParkingHub/ParkingHub.ino), four
-- spots, one building and one sidewalk. Safe to re-run.
--
-- Start the app once first (Flyway creates the tables), then:
--   mysql -u root -p smart_parking < dev/sample-data.sql

INSERT INTO campuses (id, name) VALUES
    ('EAST', 'East Campus'),
    ('WEST', 'West Campus')
ON DUPLICATE KEY UPDATE name = VALUES(name);

INSERT INTO parking_lots (lot_id, name, entrance_lat, entrance_lng, campus_id, grid_width, grid_height)
VALUES ('LOT-EAST', 'East Campus Lot', 26.3926, 49.9877, 'EAST', 10, 10)
ON DUPLICATE KEY UPDATE name = VALUES(name), campus_id = VALUES(campus_id);

INSERT INTO hardware_nodes (node_id, mac_address, ip_address)
VALUES ('ESP-EAST-01', 'AA:BB:CC:DD:EE:01', '192.168.1.50')
ON DUPLICATE KEY UPDATE ip_address = VALUES(ip_address);

-- Four spots on one hub, laid out as a row in free-form canvas world
-- units (matching the 50x90 spot size and spacing the canvas designer
-- uses) — not GPS, and not tied to any grid. Spread them out however
-- matches your real lot's layout.
INSERT INTO parking_spots (spot_num, node_id, lot_id, sensor_pin, status, x, y, rotation)
VALUES
    (1, 'ESP-EAST-01', 'LOT-EAST', 9,  'AVAILABLE', 100, 100, 0),
    (2, 'ESP-EAST-01', 'LOT-EAST', 10, 'AVAILABLE', 160, 100, 0),
    (3, 'ESP-EAST-01', 'LOT-EAST', 11, 'AVAILABLE', 220, 100, 0),
    (4, 'ESP-EAST-01', 'LOT-EAST', 12, 'AVAILABLE', 280, 100, 0)
ON DUPLICATE KEY UPDATE status = VALUES(status);

-- One sample building and one sample sidewalk, to have something
-- concrete to look at. Neither table has a natural unique key (id is a
-- plain surrogate), so these use a manual existence check instead of
-- ON DUPLICATE KEY UPDATE to stay safe to re-run.
INSERT INTO buildings (lot_id, x, y, width, height, rotation)
SELECT 'LOT-EAST', 180, 285, 160, 70, 0
WHERE NOT EXISTS (SELECT 1 FROM buildings WHERE lot_id = 'LOT-EAST');

INSERT INTO sidewalks (lot_id, x1, y1, x2, y2, width)
SELECT 'LOT-EAST', 60, 160, 340, 160, 8
WHERE NOT EXISTS (SELECT 1 FROM sidewalks WHERE lot_id = 'LOT-EAST');
