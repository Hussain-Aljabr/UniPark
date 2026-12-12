# UniPark — Smart Campus Parking

A campus parking system. ESP32 hubs with ultrasonic sensors report which spots are occupied.
Drivers see live lot maps and can reserve a spot for 5 minutes, using an anonymous device token
(no accounts, no personal data). Admins lay out lots and wire spots to sensors.

The backend is a Spring Boot 3 REST + WebSocket API. It also serves the **prototype** front end
the backend developer built to exercise the API before the real frontend existed (not the
production UI):
`/prototype/index.html` driver map, `/prototype/admin-login.html`, `/prototype/admin.html`,
`/prototype/designer.html`.

**Building a new front end? Read [docs/API.md](docs/API.md).** It has step-by-step guides for an
SVG lot map, a lot designer and an admin login page, plus the full endpoint reference.

## Run it

Needs Java 17+, MySQL 8 and Maven (or IntelliJ, which bundles it).

```bash
cd backend
mvn spring-boot:run        # http://localhost:8080
```

- **Database:** uses `smart_parking` on `localhost:3306` as `root` / `Admin`, and creates it if
  missing. Override with `DB_URL`, `DB_USERNAME` and `DB_PASSWORD`. Flyway creates and upgrades
  the tables, and an existing database from the prototype is adopted as-is.
- **First admin:** on first start the log prints a one-time password for user `admin`. Sign in
  at `/prototype/admin-login.html` and choose a new password (12+ characters).
- **Sample data (optional):** a lot with four wired spots, a building and a sidewalk:
  `mysql -u root -p smart_parking < dev/sample-data.sql`
- **No hardware?** Fake sensor readings with curl; see [API.md §7](docs/API.md#7-testing-without-hardware).
- **Health check:** `GET /actuator/health`

## Configuration

Set as environment variables.

| Variable | Default (dev) | Purpose |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` | `prod` for deployment (see below) |
| `PORT` | `8080` | HTTP port |
| `DB_URL` · `DB_USERNAME` · `DB_PASSWORD` | local `smart_parking` · `root` · `Admin` | MySQL connection |
| `JWT_SECRET` | random per start | 32+ chars. Keeps device tokens valid across restarts. |
| `HARDWARE_API_KEY` | `change-me` | Shared key the hubs send. Flash the same value into `ParkingHub.ino`. |
| `ADMIN_BOOTSTRAP_PASSWORD` | random, logged once | Password for the first `admin` account |
| `ALLOWED_ORIGINS` | none | Origins of a front end served from elsewhere, e.g. `http://localhost:5173`. Not needed with a dev-server proxy. |
| `ADMIN_COOKIE_SECURE` | `false` dev / `true` prod | Send the admin cookie over HTTPS only |
| `LOG_FILE` | `logs/smart-parking.log` | Log file (rolls at 10 MB, kept 7 days) |

**Profiles**
- **`dev` (default):** convenient defaults, SQL in the console, and a warning for each insecure
  setting.
- **`prod`:** refuses to start unless `DB_PASSWORD`, `JWT_SECRET` (32+ chars) and
  `HARDWARE_API_KEY` (16+ chars, not `change-me`) are set. The admin cookie is `Secure`, so serve
  it over HTTPS (behind a reverse proxy is fine).

## Behaviour worth knowing

- Every spot has a permanent **`id`**; front ends key on it. People and URLs use **lot ID +
  spot number**, which admins can change and which repeats across lots.
- Positions are **canvas units, not GPS**. Only a lot's entrance has latitude/longitude.
- **The sensor always wins:** a car detected on a reserved spot ends the reservation.
- **On restart every spot resets to available.** Reservations and admin sessions end too. Hubs
  re-report every sensor every 30 s, so occupied spots come back within 30 s.
- **Deletes:** deleting a lot also deletes its spots, buildings and sidewalks. A hub or campus
  that is still in use can't be deleted.

## Layout

```
smart-parking/
├── backend/
│   ├── src/main/java/com/campus/parking/
│   │   ├── controller/              REST endpoints
│   │   ├── service/                 reservations, layout, settings
│   │   ├── entity/                  JPA entities
│   │   ├── repository/              data access
│   │   ├── security/                device + admin tokens, login throttling
│   │   ├── web/                     error format, request validation
│   │   ├── config/                  security, CORS, WebSocket, startup checks
│   │   └── dto/                     request / response / WebSocket message shapes
│   ├── src/main/resources/
│   │   ├── db/migration/            Flyway schema (V1, V2, …)
│   │   ├── static/prototype/        prototype front end
│   │   └── application*.properties  settings (shared / dev / prod)
│   ├── src/test/java/…              unit tests
│   └── dev/sample-data.sql          sample data
├── hardware/ParkingHub/
│   ├── ParkingHub.ino               ESP32 firmware
│   └── secrets.example.h            template for secrets.h (not committed)
└── docs/
    ├── API.md                       API reference + front-end guides
    ├── ERD.md, ERD.png, ERD.svg     database diagram
    └── SRS_working.docx             requirements spec (draft)
```

**Tests:** `mvn test` runs the unit tests (layout bounds, input validation).

**Schema changes:** add `backend/src/main/resources/db/migration/V3__what_changed.sql`. Never
edit a migration that has already run. Hibernate checks the entities against the schema at
startup and refuses to start on a mismatch.

## Hardware

`hardware/ParkingHub/ParkingHub.ino` reads four HC-SR04 sensors. It posts changes as they
happen, plus a full resync every 30 s, to `POST /api/hardware/ingest`. Copy
`secrets.example.h` to `secrets.h` and fill in the Wi-Fi details, server URL (`INGEST_URL`)
and `API_KEY` (must match the server's `HARDWARE_API_KEY`); `secrets.h` is gitignored. Set
`NODE_ID` at the top of the sketch. Register the hub (its node ID and MAC address) in the
admin panel, then wire spots to its pins in the designer.

## Known limitations

- **One server instance:** logged-out sessions and the WebSocket broker live in memory. Running
  several instances needs a shared store and an external STOMP broker.
- **Hub authentication** is one shared API key plus a MAC check, not per-device keys.
- **Admin accounts:** only the first admin account is created automatically. There's no
  endpoint to add more; insert extra accounts into `admin_users` with a BCrypt hash.
- **Token minting:** device registration isn't rate-limited, so one person can mint many device
  tokens and get around the one-spot-per-device rule.

## A11 Frontend and Parking Layout

The frontend has been improved to support parking around building A11.

### Features

- Interactive campus map and building selection.
- Four parking areas around A11.
- Real-time parking availability and reservations.
- Google Maps directions to parking entrances.
- Improved admin dashboard with filters and pagination.
- Improved parking lot designer.

### Parking Data

| Parking area | Estimated spaces |
|---|---:|
| PF-09 | 105 |
| PF-10 | 50 |
| PF-11 | 50 |
| PF-12 | 105 |
| Total | 310 |

### Import A11 Parking Data

Start the backend once to allow Flyway to create the database tables.

From the backend directory, open MySQL:

    mysql -u root -p smart_parking

Then execute:

    SOURCE dev/a11-data.sql;

The SQL file adds the A11 parking areas and their layouts without replacing existing parking spot records.

### Integration Notes

- The original Java backend and database schema remain unchanged.
- The original hardware configuration is preserved.
- A11 parking spaces are currently unwired demonstration spaces.
- Parking capacities and map alignment are approximate.
- The system is intended for an academic project demonstration, not production deployment.
