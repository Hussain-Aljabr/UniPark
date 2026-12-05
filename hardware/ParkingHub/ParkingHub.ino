/*
 * Smart Campus Parking - ESP32 Hub Sketch
 *
 * Polls 4 HC-SR04 ultrasonic sensors, compares each reading against the
 * last known state, batches any *changes* into a single JSON array, and
 * fires one HTTP POST to the Spring Boot ingestion endpoint. This avoids
 * blocking Wi-Fi with one request per sensor per loop.
 *
 * Every FULL_RESYNC_INTERVAL_MS it also re-sends every sensor's current
 * state, changed or not. The server resets all spots to AVAILABLE when it
 * restarts, so this is how an occupied spot gets restored after a server
 * restart while this hub keeps running.
 *
 * Libraries required (Arduino Library Manager):
 *   - ArduinoJson (Benoit Blanchon)
 *   - WiFi.h / HTTPClient.h ship with the ESP32 board package
 */

#include <WiFi.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>

// ---------- Configuration ----------
const char* WIFI_SSID     = "YOUR_WIFI_SSID";
const char* WIFI_PASSWORD = "YOUR_WIFI_PASSWORD";
const char* NODE_ID       = "ESP-EAST-01";
const char* INGEST_URL    = "http://YOUR_SERVER_HOST:8080/api/hardware/ingest";
// Shared across every hub - must match hardware.ingest.api-key (HARDWARE_API_KEY
// env var) on the server. Same value on all boards; only the node's identity
// (NODE_ID / macAddress) tells them apart.
const char* API_KEY       = "change-me";

const int NUM_SENSORS = 4;

// Trig/Echo pin pairs for each HC-SR04. sensorPin[] is the LOGICAL pin
// reported to the backend (must match ParkingSpot.sensorPin in the DB) -
// it does not have to equal the physical GPIO number.
const int TRIG_PINS[NUM_SENSORS]   = {5, 18, 19, 21};
const int ECHO_PINS[NUM_SENSORS]   = {4, 17, 16, 22};
const int LOGICAL_PINS[NUM_SENSORS] = {9, 10, 11, 12};

// A spot reads OCCUPIED when the measured distance is below this threshold.
const float OCCUPIED_THRESHOLD_CM = 15.0;

const unsigned long POLL_INTERVAL_MS = 2000;

// How often to re-send every sensor's state even if nothing changed. This is
// the longest an occupied spot shows as AVAILABLE after a server restart.
const unsigned long FULL_RESYNC_INTERVAL_MS = 30000;

// ---------- State ----------
// "AVAILABLE" or "OCCUPIED" per sensor, from the last successfully-sent batch.
String lastKnownStatus[NUM_SENSORS];

unsigned long lastPollTime = 0;
unsigned long lastFullResyncTime = 0;

// NODE_ID is the stable identity for this wiring location — it stays the
// same even if this board is swapped out for a replacement. macAddress
// identifies the physical board currently reporting under that NODE_ID, so
// the backend can tell a deliberate hardware swap (admin updates the
// registered macAddress) apart from something else posting under this
// NODE_ID. Read once at boot since it never changes at runtime.
String deviceMacAddress;

// ---------- Setup ----------
void setup() {
  Serial.begin(115200);

  for (int i = 0; i < NUM_SENSORS; i++) {
    pinMode(TRIG_PINS[i], OUTPUT);
    pinMode(ECHO_PINS[i], INPUT);
    lastKnownStatus[i] = "UNKNOWN"; // forces first read to be reported
  }

  connectToWifi();
  deviceMacAddress = WiFi.macAddress();
  Serial.printf("Node %s running on hardware %s\n", NODE_ID, deviceMacAddress.c_str());
}

// ---------- Main loop ----------
void loop() {
  if (WiFi.status() != WL_CONNECTED) {
    connectToWifi();
  }

  unsigned long now = millis();
  if (now - lastPollTime >= POLL_INTERVAL_MS) {
    lastPollTime = now;
    pollSensorsAndReportChanges();
  }
}

void connectToWifi() {
  Serial.printf("Connecting to Wi-Fi: %s\n", WIFI_SSID);
  WiFi.begin(WIFI_SSID, WIFI_PASSWORD);

  unsigned long start = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - start < 15000) {
    delay(300);
    Serial.print(".");
  }

  if (WiFi.status() == WL_CONNECTED) {
    Serial.printf("\nWi-Fi connected. IP: %s\n", WiFi.localIP().toString().c_str());
  } else {
    Serial.println("\nWi-Fi connection failed, will retry next loop.");
  }
}

// Returns distance in cm, or -1.0 on timeout/no echo.
float readDistanceCm(int trigPin, int echoPin) {
  digitalWrite(trigPin, LOW);
  delayMicroseconds(2);
  digitalWrite(trigPin, HIGH);
  delayMicroseconds(10);
  digitalWrite(trigPin, LOW);

  // 30ms timeout (~5m range) so one dead sensor can't block the loop
  long duration = pulseIn(echoPin, HIGH, 30000UL);
  if (duration == 0) {
    return -1.0;
  }
  return (duration * 0.0343f) / 2.0f;
}

void pollSensorsAndReportChanges() {
  // Evaluate all pins sequentially and build up only the deltas, or every
  // pin when a periodic full resync is due.
  unsigned long now = millis();
  bool fullResync = (now - lastFullResyncTime >= FULL_RESYNC_INTERVAL_MS);

  StaticJsonDocument<512> doc;
  doc["nodeId"] = NODE_ID;
  doc["macAddress"] = deviceMacAddress;
  JsonArray updates = doc.createNestedArray("updates");

  for (int i = 0; i < NUM_SENSORS; i++) {
    float distance = readDistanceCm(TRIG_PINS[i], ECHO_PINS[i]);

    if (distance < 0) {
      Serial.printf("Sensor %d (pin %d): no echo, skipping\n", i, LOGICAL_PINS[i]);
      continue;
    }

    String currentStatus = (distance <= OCCUPIED_THRESHOLD_CM) ? "OCCUPIED" : "AVAILABLE";

    if (fullResync || currentStatus != lastKnownStatus[i]) {
      JsonObject update = updates.createNestedObject();
      update["pin"] = LOGICAL_PINS[i];
      update["status"] = currentStatus;

      // Optimistically update local state now; if the POST fails below we
      // roll back so the next poll re-attempts the same change.
      lastKnownStatus[i] = currentStatus;
    }
  }

  if (updates.size() == 0) {
    return; // nothing changed since last poll — save the HTTP round trip
  }

  bool sent = sendBatch(doc);
  if (sent && fullResync) {
    lastFullResyncTime = now;
  }
  if (!sent) {
    // Revert so we retry these changes on the next poll instead of
    // silently dropping them.
    for (JsonObject update : updates) {
      // Find the index this logical pin corresponds to and reset it to
      // force a resend next cycle.
      int pin = update["pin"];
      for (int i = 0; i < NUM_SENSORS; i++) {
        if (LOGICAL_PINS[i] == pin) {
          lastKnownStatus[i] = "UNKNOWN";
        }
      }
    }
  }
}

bool sendBatch(StaticJsonDocument<512>& doc) {
  if (WiFi.status() != WL_CONNECTED) {
    Serial.println("Skipping send: Wi-Fi not connected");
    return false;
  }

  String payload;
  serializeJson(doc, payload);

  HTTPClient http;
  http.begin(INGEST_URL);
  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-API-Key", API_KEY);
  http.setTimeout(5000);

  Serial.print("POSTing batch: ");
  Serial.println(payload);

  int httpCode = http.POST(payload);

  bool success = (httpCode >= 200 && httpCode < 300);
  if (success) {
    Serial.printf("Ingest OK (%d): %s\n", httpCode, http.getString().c_str());
  } else {
    Serial.printf("Ingest FAILED (%d)\n", httpCode);
  }

  http.end();
  return success;
}
