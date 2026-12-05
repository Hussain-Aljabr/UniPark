-- Schema as of release 1.0.0. On a database that already has these tables
-- (created by the prototype's Hibernate ddl-auto=update), Flyway skips this
-- file: spring.flyway.baseline-on-migrate marks the existing schema as V1.

CREATE TABLE campuses (
    id   VARCHAR(32)  NOT NULL,
    name VARCHAR(128) NOT NULL,
    PRIMARY KEY (id)
) ENGINE=InnoDB;

CREATE TABLE parking_lots (
    lot_id       VARCHAR(64)  NOT NULL,
    name         VARCHAR(128) NULL,
    entrance_lat DOUBLE       NOT NULL,
    entrance_lng DOUBLE       NOT NULL,
    grid_width   INT          NOT NULL DEFAULT 20,
    grid_height  INT          NOT NULL DEFAULT 20,
    campus_id    VARCHAR(32)  NOT NULL,
    PRIMARY KEY (lot_id),
    CONSTRAINT fk_parking_lots_campus FOREIGN KEY (campus_id) REFERENCES campuses (id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE hardware_nodes (
    node_id     VARCHAR(64) NOT NULL,
    mac_address VARCHAR(32) NULL,
    ip_address  VARCHAR(45) NULL,
    PRIMARY KEY (node_id),
    UNIQUE KEY uq_hardware_nodes_mac (mac_address)
) ENGINE=InnoDB;

CREATE TABLE parking_spots (
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    spot_num          INT         NOT NULL,
    lot_id            VARCHAR(64) NOT NULL,
    node_id           VARCHAR(64) NULL,
    sensor_pin        INT         NULL,
    status            ENUM('AVAILABLE','PENDING_ARRIVAL','OCCUPIED') NOT NULL,
    x                 DOUBLE      NOT NULL,
    y                 DOUBLE      NOT NULL,
    rotation          DOUBLE      NOT NULL,
    hold_expires_at   DATETIME(6) NULL,
    held_by_device_id VARCHAR(64) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_parking_spots_lot_spot (lot_id, spot_num),
    CONSTRAINT fk_parking_spots_lot  FOREIGN KEY (lot_id)  REFERENCES parking_lots (lot_id),
    CONSTRAINT fk_parking_spots_node FOREIGN KEY (node_id) REFERENCES hardware_nodes (node_id)
) ENGINE=InnoDB;

CREATE TABLE buildings (
    id       BIGINT      NOT NULL AUTO_INCREMENT,
    lot_id   VARCHAR(64) NOT NULL,
    x        DOUBLE      NOT NULL,
    y        DOUBLE      NOT NULL,
    width    DOUBLE      NOT NULL,
    height   DOUBLE      NOT NULL,
    rotation DOUBLE      NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_buildings_lot FOREIGN KEY (lot_id) REFERENCES parking_lots (lot_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE sidewalks (
    id     BIGINT      NOT NULL AUTO_INCREMENT,
    lot_id VARCHAR(64) NOT NULL,
    x1     DOUBLE      NOT NULL,
    y1     DOUBLE      NOT NULL,
    x2     DOUBLE      NOT NULL,
    y2     DOUBLE      NOT NULL,
    width  DOUBLE      NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_sidewalks_lot FOREIGN KEY (lot_id) REFERENCES parking_lots (lot_id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE admin_users (
    id                     BIGINT       NOT NULL AUTO_INCREMENT,
    username               VARCHAR(64)  NOT NULL,
    password_hash          VARCHAR(100) NOT NULL,
    enabled                BIT(1)       NOT NULL,
    must_change_password   BIT(1)       NOT NULL,
    failed_attempts        INT          NOT NULL,
    locked_until           DATETIME(6)  NULL,
    last_login_at          DATETIME(6)  NULL,
    credentials_changed_at DATETIME(6)  NOT NULL,
    created_at             DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_admin_users_username (username)
) ENGINE=InnoDB;
