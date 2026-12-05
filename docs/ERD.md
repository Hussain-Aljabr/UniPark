# UniPark ERD

Source: the Flyway migrations in `backend/src/main/resources/db/migration/`. Drawing-only columns
are left out: `parking_spots.x/y/rotation`, `parking_lots.grid_width/grid_height` (legacy) and
the `buildings` and `sidewalks` tables, which belong to a lot and are deleted with it.

`ERD.png` and `ERD.svg` were drawn from an earlier version. The diagram below is current.

```mermaid
erDiagram
    campuses ||--o{ parking_lots : has
    parking_lots ||--o{ parking_spots : contains
    hardware_nodes |o--o{ parking_spots : "reads sensors of"

    campuses {
        varchar(32) id PK
        varchar(128) name
    }
    parking_lots {
        varchar(64) lot_id PK
        varchar(128) name "NULL"
        double entrance_lat
        double entrance_lng
        varchar(32) campus_id FK
    }
    hardware_nodes {
        varchar(64) node_id PK
        varchar(32) mac_address UK "NULL"
        varchar(45) ip_address "NULL"
    }
    parking_spots {
        bigint id PK
        varchar(64) lot_id FK "unique together with spot_num"
        int spot_num "unique only within its lot"
        enum status "AVAILABLE | PENDING_ARRIVAL | OCCUPIED"
        varchar(64) node_id FK "NULL"
        int sensor_pin "NULL; node_id + sensor_pin unique (enforced by the API)"
        varchar(64) held_by_device_id "NULL"
        datetime(6) hold_expires_at "NULL, UTC"
    }
    admin_users {
        bigint id PK
        varchar(64) username UK "stored lowercase"
        varchar(100) password_hash "BCrypt"
        bit enabled
        bit must_change_password
        int failed_attempts
        datetime(6) locked_until "NULL"
        datetime(6) last_login_at "NULL"
        datetime(6) credentials_changed_at
        datetime(6) created_at
    }
    app_settings {
        int id PK "always 1"
        bit one_spot_per_device_enforced
        bit show_lot_id_enabled
        bit force_splash_enabled
    }
```
