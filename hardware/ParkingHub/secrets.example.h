// Template for the ESP32 hub credentials.
// Copy this file to secrets.h (same folder) and fill in the real values.
// secrets.h is in .gitignore: never commit real credentials.
#pragma once

#define WIFI_SSID      "YOUR_WIFI_SSID"
#define WIFI_PASSWORD  "YOUR_WIFI_PASSWORD"

// Backend ingestion endpoint: the dev machine's LAN IP during development
// (not localhost - that would be the ESP32 itself), the real server later.
#define INGEST_URL     "http://YOUR_SERVER_HOST:8080/api/hardware/ingest"

// Must match HARDWARE_API_KEY on the server. Same value on every hub.
// Get it from the team password manager.
#define API_KEY        "change-me"
