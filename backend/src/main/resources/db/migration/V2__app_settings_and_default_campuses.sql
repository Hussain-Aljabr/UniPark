-- App-wide settings, previously held in memory and lost on every restart.
-- Always exactly one row (id = 1).
CREATE TABLE app_settings (
    id                          INT    NOT NULL,
    one_spot_per_device_enforced BIT(1) NOT NULL,
    show_lot_id_enabled         BIT(1) NOT NULL,
    force_splash_enabled        BIT(1) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

INSERT INTO app_settings (id, one_spot_per_device_enforced, show_lot_id_enabled, force_splash_enabled)
VALUES (1, b'1', b'1', b'0');

-- Every lot needs a campus. Seed the two the project started with; existing
-- rows are left alone. More can be added with POST /api/admin/campuses.
INSERT IGNORE INTO campuses (id, name) VALUES
    ('EAST', 'East Campus'),
    ('WEST', 'West Campus');
