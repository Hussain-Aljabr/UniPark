# UniPark API

REST + WebSocket API of the UniPark backend (v1.0.0). Sections 3–5 are step-by-step guides for
the three front ends most projects need: the driver's SVG map, the lot designer, and the admin
login page. Section 6 is the full endpoint reference.

1. [Basics](#1-basics)
2. [Live updates (WebSocket)](#2-live-updates-websocket)
3. [Guide: SVG lot map](#3-guide-svg-lot-map)
4. [Guide: lot designer](#4-guide-lot-designer)
5. [Guide: admin login page](#5-guide-admin-login-page)
6. [Endpoint reference](#6-endpoint-reference)
7. [Testing without hardware](#7-testing-without-hardware)

---

## 1. Basics

**Base URL** `http://localhost:8080`. All bodies are JSON. Send `Content-Type: application/json`
with every request that has a body.

**Errors** always have this shape, with a matching HTTP status:

```json
{ "error": "not_found", "message": "Unknown lot: LOT-X" }
```

`message` is safe to show to the user. `error` is a stable code to branch on:

| Status | `error` codes |
|---|---|
| 400 | `bad_request`, `invalid_password` |
| 401 | `unauthorized` (admin not logged in), `invalid_credentials`, `device_token_required`, `invalid_api_key` |
| 403 | `password_change_required`, `forbidden`, `mac_mismatch` |
| 404 | `not_found` |
| 405 / 413 / 415 | `method_not_allowed` / `payload_too_large` / `unsupported_media_type` |
| 409 | `conflict`, `spot_unavailable`, `already_holding`, `not_holding` |
| 429 | `too_many_attempts` (read the `Retry-After` header, in seconds) |
| 500 | `internal_error` |

**Three kinds of caller**

| Caller | How it authenticates |
|---|---|
| Driver page | Anonymous device token: `POST /api/devices/register` once, store the token, send `Authorization: Bearer <token>`. No accounts, no personal data. |
| Admin pages | HttpOnly session cookie set by `POST /api/admin/auth/login`. JavaScript can't read it; the browser sends it automatically. |
| ESP32 hub | `X-API-Key` header. Not for browsers. |

**Rules that trip people up**

- **Key spots by `id`; show `spotNum`.** `id` never changes, even when an admin renumbers the
  spot. URLs address a spot by `lotId` + `spotNum`: numbers are unique within a lot, and two
  lots can both have spot 1.
- **IDs go in URLs**, so encode them: `encodeURIComponent("CCSIT-NORTH EAST")`. Lot, hub and
  campus IDs may contain letters, digits, spaces, `-`, `_` and `.`.
- **Positions are canvas units, not GPS.** `x`, `y` is a shape's center and `rotation` is
  degrees clockwise. Only a lot's entrance (`entranceLat`, `entranceLng`) is a real-world
  coordinate, for a street map.
- **Times** are ISO-8601 UTC strings, e.g. `"2026-12-04T08:45:42.627Z"`.
- **Reservations** last 5 minutes. A background job frees expired ones every 30 seconds, so a
  hold can outlive `holdExpiresAt` by up to 30 seconds.
- **On server restart, every spot resets to `AVAILABLE`.** Hubs re-send their sensors every 30
  seconds, so truly occupied spots come back within 30 seconds. Reservations and admin sessions
  don't survive a restart. Device tokens do if `JWT_SECRET` is set.

**Running your front end on its own dev server** (Vite, CRA, Angular …):

- **Recommended: proxy** `/api` and `/ws` to the backend. The browser then sees one origin, so
  you don't need CORS, and cookies and WebSockets just work. Vite example (keep `changeOrigin`
  off):

  ```js
  // vite.config.js
  export default {
    server: {
      proxy: {
        "/api": "http://localhost:8080",
        "/ws": { target: "http://localhost:8080", ws: true },
      },
    },
  };
  ```

- **Or allow your origin**: start the backend with `ALLOWED_ORIGINS=http://localhost:5173`, call
  it by full URL, and use `credentials: "include"` on admin requests. The admin cookie only works
  if both are the same *site* (any port on `localhost` counts).

---

## 2. Live updates (WebSocket)

STOMP over WebSocket. There are no client-to-server messages: subscribe and apply what arrives.

- **SockJS clients:** `new SockJS("/ws")`
- **Plain WebSocket clients** (e.g. `@stomp/stompjs` `brokerURL`): `ws://<host>/ws/websocket` (`wss://` on HTTPS)
- Only the backend's own origin (and `ALLOWED_ORIGINS`) may connect.

```js
import { Client } from "@stomp/stompjs";
const scheme = location.protocol === "https:" ? "wss" : "ws";
const client = new Client({ brokerURL: `${scheme}://${location.host}/ws/websocket`, reconnectDelay: 3000 });
client.onConnect = () => {
  client.subscribe("/topic/spots", (m) => onSpot(JSON.parse(m.body)));
  // …the other topics…
  refetchLayout(); // re-sync after every (re)connect: events sent while disconnected are lost
};
client.activate();
```

| Topic | Payload | Sent when |
|---|---|---|
| `/topic/spots` | `{id, spotNum, previousSpotNum, lotId, status, x, y, rotation}` | A spot is created, moved, renumbered, reserved, released, expired or changed by a sensor. `previousSpotNum` is the old number on a renumber, otherwise null. |
| `/topic/spots/deleted` | `{id: "<spotNum>", lotId, spotId}` | A spot is deleted. `spotId` is its `id`. |
| `/topic/lots` | `{lotId, name, entranceLat, entranceLng, campusId, gridWidth, gridHeight}` | A lot is created or edited |
| `/topic/lots/deleted` | `{id: "<lotId>", lotId}` | A lot is deleted. Drop everything in it. |
| `/topic/buildings` | a [Building](#buildings) | A building is created or edited |
| `/topic/buildings/deleted` | `{id: "<id>", lotId}` | A building is deleted |
| `/topic/sidewalks` | a [Sidewalk](#sidewalks) | A sidewalk is created or edited |
| `/topic/sidewalks/deleted` | `{id: "<id>", lotId}` | A sidewalk is deleted |
| `/topic/layout` | `{event: "REFRESH"}` | A hub is created, edited or deleted. Re-fetch `/api/admin/nodes`. |

`/topic/spots` doesn't say who holds a spot. Your own reservation's details come from the
`POST …/intent` response and from `mine` on the next layout fetch. In `deleted` messages `id` is
always a string, even for numbers.

---

## 3. Guide: SVG lot map

The driver view: draw one lot, color spots by status, and let the driver reserve one.

**1. Get a device token** on first load, and keep it in `localStorage`:

```js
async function deviceToken() {
  let t = localStorage.getItem("deviceToken");
  if (!t) {
    t = (await (await fetch("/api/devices/register", { method: "POST" })).json()).token;
    localStorage.setItem("deviceToken", t);
  }
  return t;
}
```

If any call returns **401 `device_token_required`**, the server no longer accepts the token (for
example, it restarted without `JWT_SECRET`). Register again and retry once.

**2. Pick a lot:** `GET /api/lots`, optionally grouped by `campus.id` (`GET /api/campuses` gives
names).

**3. Load everything for the lot in one call** (send the token so your reservation shows as
`mine`):

```
GET /api/lots/{lotId}/layout     Authorization: Bearer <token>
```

```json
{
  "lot": { "lotId": "LOT-EAST", "name": "East Campus Lot", "entranceLat": 26.3926, "entranceLng": 49.9877,
           "campus": { "id": "EAST", "name": "East Campus" }, "gridWidth": 10, "gridHeight": 10 },
  "spotSize": { "width": 50.0, "height": 90.0 },
  "spots": [
    { "id": 1, "spotNum": 1, "lotId": "LOT-EAST", "status": "AVAILABLE", "x": 100.0, "y": 100.0, "rotation": 0.0,
      "mine": false, "holdExpiresAt": null }
  ],
  "buildings": [ { "id": 1, "lotId": "LOT-EAST", "x": 180.0, "y": 285.0, "width": 160.0, "height": 70.0, "rotation": 0.0 } ],
  "sidewalks": [ { "id": 1, "lotId": "LOT-EAST", "x1": 60.0, "y1": 160.0, "x2": 340.0, "y2": 160.0, "width": 8.0 } ],
  "bounds": { "minX": 56.0, "minY": 55.0, "maxX": 344.0, "maxY": 320.0 }
}
```

**4. Draw it.** Spots and buildings are rectangles centered on `(x, y)` and rotated around that
center. `bounds` is the exact box around everything, rotation included, or `null` for an empty
lot. Add padding and use it as the `viewBox`:

```js
const P = 40, b = layout.bounds ?? { minX: 0, minY: 0, maxX: 400, maxY: 400 };
svg.setAttribute("viewBox", `${b.minX - P} ${b.minY - P} ${b.maxX - b.minX + 2 * P} ${b.maxY - b.minY + 2 * P}`);

const { width: W, height: H } = layout.spotSize;
for (const s of layout.spots) {
  // <rect x={s.x - W/2} y={s.y - H/2} width={W} height={H} transform={`rotate(${s.rotation} ${s.x} ${s.y})`} />
}
for (const b of layout.buildings) {
  // <rect x={b.x - b.width/2} y={b.y - b.height/2} width={b.width} height={b.height} transform={`rotate(${b.rotation} ${b.x} ${b.y})`} />
}
for (const w of layout.sidewalks) {
  // <line x1={w.x1} y1={w.y1} x2={w.x2} y2={w.y2} stroke-width={w.width} />
}
```

Status colors: `AVAILABLE` free, `PENDING_ARRIVAL` reserved (yours if `mine`), `OCCUPIED` taken.

**5. Reserve and release:**

```
POST   /api/spots/{lotId}/{spotNum}/intent    Authorization: Bearer <token>   → the spot, mine: true, holdExpiresAt
DELETE /api/spots/{lotId}/{spotNum}/intent    Authorization: Bearer <token>   → the spot, status AVAILABLE
```

A 409 means: `spot_unavailable` (someone else got it first), `already_holding` (this device
already holds another spot while one-spot-per-device is on) or `not_holding` (on release). Show
`message`. Count down from `holdExpiresAt`.

**6. Stay live.** Subscribe to `/topic/spots`, `/topic/spots/deleted`, `/topic/buildings*`,
`/topic/sidewalks*`, `/topic/lots` and `/topic/lots/deleted`. Ignore messages whose `lotId`
isn't the open lot. Replace items by key (spots by `id`), or remove them. Recompute your viewBox if things move,
or re-fetch the layout. If a `/topic/spots` message changes your reserved spot to anything but
`PENDING_ARRIVAL`, your hold is over: you parked, it expired, or someone else parked there.

**7. Street map (optional).** `lot.entranceLat/entranceLng` is the entrance. For a directions
link use `https://www.google.com/maps/dir/?api=1&destination=<lat>,<lng>`. With OpenStreetMap
tiles, set the tile layer's `referrerPolicy: "strict-origin-when-cross-origin"`: the backend sends
`Referrer-Policy: same-origin`, and OSM rejects tile requests that have no referrer (403).

**Settings that affect the map** (`GET /api/settings`, public): `showLotIdEnabled` (show the
lot ID next to its name), `forceSplashEnabled` (show your splash screen on every load), and
`oneSpotPerDeviceEnforced`.

---

## 4. Guide: lot designer

An admin tool to lay out lots. Every call below needs the admin session (section 5).

**1. Choose or create a lot.** List with `GET /api/admin/lots`. Create with
`POST /api/admin/lots` `{lotId, name, entranceLat, entranceLng, campusId}`. A lot needs a campus:
`GET /api/campuses`, or create one with `POST /api/admin/campuses` `{id, name}`.

**2. Load it** with the same `GET /api/lots/{lotId}/layout` the map uses. It has all the
geometry and `spotSize`, which is fixed: spots can't be resized. For wiring details (which hub
and pin each spot uses, and any current hold) also load `GET /api/admin/spots?lotId={lotId}` and
`GET /api/admin/nodes`.

**3. Edit.** Each change is one small call. Save as you go, or diff and send the calls on
"Save".

| Action | Call |
|---|---|
| Add spot | `POST /api/admin/spots` `{lotId, x, y, rotation}`. Leave out `spotNum` to get the next free number. |
| Move / rotate spot | `PUT /api/admin/lots/{lotId}/spots/{spotNum}` `{x, y, rotation}` |
| Renumber spot | `PUT …/spots/{spotNum}` `{spotNum: 12}`. 409 if 12 is taken. The spot keeps its `id`. |
| Wire spot to a sensor | `PUT …/spots/{spotNum}` `{nodeId, sensorPin}`. 409 if that pin is already wired. |
| Unwire spot | `DELETE /api/admin/lots/{lotId}/spots/{spotNum}/hardware` |
| Delete spot | `DELETE /api/admin/lots/{lotId}/spots/{spotNum}` |
| Add / edit / delete building | `POST /api/admin/buildings` `{lotId, x, y, width, height, rotation}` · `PUT /api/admin/buildings/{id}` · `DELETE …/{id}` |
| Add / edit / delete sidewalk | `POST /api/admin/sidewalks` `{lotId, x1, y1, x2, y2, width}` · `PUT /api/admin/sidewalks/{id}` · `DELETE …/{id}` |
| Rename lot / move entrance | `PUT /api/admin/lots/{lotId}` `{name, entranceLat, entranceLng, campusId}` (any subset) |
| Delete lot | `DELETE /api/admin/lots/{lotId}`. Removes its spots, buildings and sidewalks too. Ask for confirmation first. |

All `PUT`s are partial: leave out a field, or send it as `null`, to keep its value.

**4. Multiple editors.** Subscribe to the same topics as the map, plus `/topic/layout` for hubs.
Edits made by another admin arrive as events. If a save returns 409 or 404, someone changed that
item first: re-fetch the layout.

**5. Snapping and rows** are client-side. The backend only stores each shape's center and
rotation. A "row of spots" is several spots; a multi-segment path is several sidewalks.

---

## 5. Guide: admin login page

The session is an HttpOnly cookie (`ADMIN_SESSION`, `SameSite=Strict`, `Path=/api/admin`,
`Secure` in production). Your JavaScript never sees it: ask the server who is logged in. On the
same origin `fetch` sends it automatically. Cross-origin, add `credentials: "include"`.

**On every admin page load**, check the session:

```
GET /api/admin/auth/me   → 200 { "username": "admin", "expiresAt": "2026-12-04T09:45:00Z", "mustChangePassword": false }
                         → 401 { "error": "unauthorized", … }       → show the login form
```

**Log in:**

```
POST /api/admin/auth/login   { "username": "admin", "password": "…" }
```

| Response | Meaning | What to show |
|---|---|---|
| 200 `{username, expiresAt, mustChangePassword}` | Logged in, cookie set | If `mustChangePassword`, the change-password form; else the admin app |
| 401 `invalid_credentials` | Wrong username or password, or the account is locked or disabled. Deliberately the same answer for all. | "Invalid username or password" |
| 429 `too_many_attempts` | Too many failures from this IP (20 in 15 min) | "Try again in N minutes" from `Retry-After` (seconds) |
| 413 `payload_too_large` | Body over 1 KB | — |

Usernames are case-insensitive. After 5 wrong passwords an account locks for 15 minutes, even
for the right password. The response stays the generic 401.

**First login / forced password change.** The first admin account is created on first start
with a one-time password, which is printed in the server log or set with
`ADMIN_BOOTSTRAP_PASSWORD`. Until it's changed, every admin route except `/api/admin/auth/*`
answers **403 `password_change_required`**: send the user to your change-password form.

```
POST /api/admin/auth/password   { "currentPassword": "…", "newPassword": "…" }
  → 200 {username, expiresAt, mustChangePassword: false}  (new cookie; every other session of this account is logged out)
  → 400 invalid_password  — show `message`, e.g. "Password must be at least 12 characters"
```

Password rules: at least 12 characters, at most 72 bytes, not only spaces, must not contain the
username, must differ from the current one.

**Log out:** `POST /api/admin/auth/logout` → 204, cookie cleared.

**Session expiry.** Sessions last 60 minutes (`expiresAt`) and aren't extended. A server
restart also ends them. Handle **401 from any admin call** by going back to the login form, and
optionally warn the user shortly before `expiresAt`.

---

## 6. Endpoint reference

`*` = required field. **PUT bodies are partial**: fields left out or `null` keep their value.

### Public (no auth)

| Method | Path | Returns |
|---|---|---|
| POST | `/api/devices/register` | `{deviceId, token}`. The token is valid for 30 days. |
| GET | `/api/settings` | `{oneSpotPerDeviceEnforced, showLotIdEnabled, forceSplashEnabled}` |
| GET | `/api/campuses` | `[{id, name}]` |
| GET | `/api/lots` | `[Lot]` sorted by `lotId` |
| GET | `/api/lots/{lotId}` | `Lot`, 404 |
| GET | `/api/lots/{lotId}/layout` | `{lot, spotSize, spots, buildings, sidewalks, bounds}`, 404. See [section 3](#3-guide-svg-lot-map). |
| GET | `/api/spots?lotId=` | `[Spot]`. `lotId` is optional; 404 if it names no lot. |
| GET | `/actuator/health` | `{"status":"UP"}` |

**Lot** `{lotId, name, entranceLat, entranceLng, campus: {id, name}, gridWidth, gridHeight}`.
`gridWidth`/`gridHeight` are legacy and unused.
**Spot** `{id, spotNum, lotId, status, x, y, rotation, mine, holdExpiresAt}`. `id` is the
permanent key. `mine` is true only for
the device holding it, and `holdExpiresAt` is null unless `mine`.

### Driver (device token)

| Method | Path | Returns |
|---|---|---|
| POST | `/api/spots/{lotId}/{spotNum}/intent` | Reserve for 5 min → `Spot`. 401, 404, 409 `spot_unavailable` / `already_holding` |
| DELETE | `/api/spots/{lotId}/{spotNum}/intent` | Release your hold → `Spot`. 401, 404, 409 `not_holding` |

### Admin session

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/admin/auth/login` | `{username*, password*}` | `SessionInfo` + cookie. 401, 429 |
| GET | `/api/admin/auth/me` | — | `SessionInfo`, 401 |
| POST | `/api/admin/auth/password` | `{currentPassword*, newPassword*}` | `SessionInfo` + new cookie. 400 |
| POST | `/api/admin/auth/logout` | — | 204 |

`SessionInfo` = `{username, expiresAt, mustChangePassword}`.

### Admin (session required)

#### Settings

| Method | Path | Body | Returns |
|---|---|---|---|
| PUT | `/api/admin/settings` | any of `oneSpotPerDeviceEnforced`, `showLotIdEnabled`, `forceSplashEnabled` (booleans) | all three. 400 on an unknown key. Stored in the database. |

`GET /api/admin/settings` also exists (public, same as `/api/settings`) for older pages.

#### Campuses

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/admin/campuses` | `{id*, name*}`, id ≤ 32 chars | `{id, name}`. 409 duplicate |
| PUT | `/api/admin/campuses/{id}` | `{name*}` | `{id, name}`, 404 |
| DELETE | `/api/admin/campuses/{id}` | — | 204, 404, 409 if any lot uses it |

#### Lots

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/api/admin/lots` | — | `[Lot]` |
| POST | `/api/admin/lots` | `{lotId*, entranceLat*, entranceLng*, campusId*, name}`, lotId ≤ 64 chars, lat −90…90, lng −180…180 | `Lot`. 400, 409 duplicate (case-insensitive) |
| PUT | `/api/admin/lots/{lotId}` | `{name, entranceLat, entranceLng, campusId}`; `name: ""` clears it | `Lot`, 400, 404 |
| DELETE | `/api/admin/lots/{lotId}` | — | 204 (with its spots, buildings, sidewalks), 404 |

#### Hubs (hardware nodes)

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/api/admin/nodes` | — | `[{nodeId, macAddress, ipAddress}]` |
| POST | `/api/admin/nodes` | `{macAddress*, nodeId, ipAddress}`, MAC = 12 hex digits in any format. Without `nodeId` the id becomes `DEV-` + the 12 MAC digits | node. 400 missing/invalid MAC, 409 duplicate id or MAC |
| PUT | `/api/admin/nodes/{nodeId}` | `{macAddress, ipAddress}`; `""` clears | node. 400, 404, 409 |
| DELETE | `/api/admin/nodes/{nodeId}` | — | 204, 404, 409 if spots are still wired to it |

`ipAddress` is updated automatically from the hub's last report.

#### Spots

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/api/admin/spots?lotId=` | — | `[AdminSpot]`, `lotId` optional |
| POST | `/api/admin/spots` | `{lotId*, x*, y*, rotation, spotNum, nodeId, sensorPin, status}` | `AdminSpot`. 400, 409 (number or pin taken) |
| PUT | `/api/admin/lots/{lotId}/spots/{spotNum}` | `{spotNum, x, y, rotation, nodeId, sensorPin, status}` | `AdminSpot`. 400, 404, 409 |
| DELETE | `/api/admin/lots/{lotId}/spots/{spotNum}/hardware` | — | `AdminSpot` unwired, 404 |
| DELETE | `/api/admin/lots/{lotId}/spots/{spotNum}` | — | 204, 404 |

- `spotNum` ≥ 0. Leave it out on create to get the lot's highest number + 1. On update it
  renumbers the spot.
- `nodeId` and `sensorPin` go together (or neither). One pin on one hub can feed only one spot.
- `status` may be set to `AVAILABLE` or `OCCUPIED`. Changing it clears any driver's hold.
  Sending the current value is a no-op. Holds (`PENDING_ARRIVAL`) only come from drivers.

**AdminSpot** `{id, spotNum, status, x, y, rotation, sensorPin, holdExpiresAt, heldByDeviceId,
hardwareNode: {nodeId, macAddress, ipAddress} | null, parkingLot: Lot}`.

#### Buildings

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/api/admin/buildings?lotId=` | — | `[Building]` |
| POST | `/api/admin/buildings` | `{lotId*, x*, y*, width*, height*, rotation}`, width/height > 0 | `Building`, 400 |
| PUT | `/api/admin/buildings/{id}` | `{x, y, width, height, rotation}` | `Building`, 400, 404 |
| DELETE | `/api/admin/buildings/{id}` | — | 204, 404 |

**Building** `{id, lotId, x, y, width, height, rotation}`: a rectangle centered on `(x, y)`.

#### Sidewalks

| Method | Path | Body | Returns |
|---|---|---|---|
| GET | `/api/admin/sidewalks?lotId=` | — | `[Sidewalk]` |
| POST | `/api/admin/sidewalks` | `{lotId*, x1*, y1*, x2*, y2*, width}`, width > 0, default 8 | `Sidewalk`, 400 |
| PUT | `/api/admin/sidewalks/{id}` | `{x1, y1, x2, y2, width}` | `Sidewalk`, 400, 404 |
| DELETE | `/api/admin/sidewalks/{id}` | — | 204, 404 |

**Sidewalk** `{id, lotId, x1, y1, x2, y2, width}`: a line segment `width` units thick.

### Hardware (`X-API-Key`)

`POST /api/hardware/ingest`:

```json
{ "nodeId": "ESP-EAST-01", "macAddress": "24:6F:28:AA:BB:CC",
  "updates": [ { "pin": 9, "status": "OCCUPIED" }, { "pin": 10, "status": "AVAILABLE" } ] }
```

At least one of `nodeId` and `macAddress` is required. Without `nodeId`, the hub is found by its
MAC. With `nodeId`, if that hub has a MAC registered, `macAddress` must be sent and must match it
(in any format). `status` is `AVAILABLE` or `OCCUPIED`. A sensor always wins over a
reservation. Response: `{"applied": n, "unresolved": m}`, where unknown pins and bad statuses
are skipped and counted. Errors: 400 (unknown hub, missing fields), 401 `invalid_api_key`, 403
`mac_mismatch`, 409 (MAC registered twice). Hubs send changes as they happen plus every sensor
every 30 s.

---

## 7. Testing without hardware

Act as a hub with curl (use the backend's `HARDWARE_API_KEY`, default `change-me`). The hub must
be registered and the pin wired to a spot first. `backend/dev/sample-data.sql` sets up hub
`ESP-EAST-01` (MAC `AA:BB:CC:DD:EE:01`) with pins 9–12 wired to spots 1–4 of `LOT-EAST`:

```bash
curl -X POST http://localhost:8080/api/hardware/ingest \
  -H "Content-Type: application/json" -H "X-API-Key: change-me" \
  -d '{"macAddress":"AA:BB:CC:DD:EE:01","updates":[{"pin":9,"status":"OCCUPIED"}]}'
```

Reserve a spot as a driver:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/devices/register | sed 's/.*"token":"\([^"]*\)".*/\1/')
curl -X POST http://localhost:8080/api/spots/LOT-EAST/1/intent -H "Authorization: Bearer $TOKEN"
```
