#include <Arduino.h>
#include <WiFi.h>
#include <WebServer.h>
#include <ESPmDNS.h>
#include <ArduinoJson.h>
#include <ctype.h>
#include <string.h>

#include "wifi_config.h"

// HTTP JSON authority for the phone app and the ESP32-S3 TFT.
// Paths match JARVIS-SmartHome: /health /devices /devices/{id} /scenes /sensors /system
static constexpr char PROTOCOL[] = "jarvis-home/1";
static constexpr uint16_t HTTP_PORT = 80;
static constexpr uint32_t WIFI_RETRY_MS = 5000;

static const char *DEVICE_IDS[] = {
  "light_1", "light_2", "led_tube", "led_bulb", "fan", "tv_power", "water_pump"
};
static const char *DEVICE_PATHS[] = {
  "/devices/light_1", "/devices/light_2", "/devices/led_tube", "/devices/led_bulb",
  "/devices/fan", "/devices/tv_power", "/devices/water_pump"
};
static const char *DEVICE_NAMES[] = {
  "Light 1", "Light 2", "LED Tube", "LED Bulb", "Fan", "TV Power", "Water Pump"
};
static const uint8_t RELAY_PINS[] = {
  JARVIS_PIN_LIGHT_1, JARVIS_PIN_LIGHT_2, JARVIS_PIN_LED_TUBE, JARVIS_PIN_LED_BULB,
  JARVIS_PIN_FAN, JARVIS_PIN_TV_POWER, JARVIS_PIN_WATER_PUMP
};
static constexpr size_t DEVICE_COUNT = sizeof(DEVICE_IDS) / sizeof(DEVICE_IDS[0]);

static bool deviceState[DEVICE_COUNT] = {false, false, false, false, false, false, false};
static char activeScene[16] = "MANUAL";
static uint32_t revision = 1;
static uint32_t lastChangeMs = 0;
static uint32_t lastWifiAttemptMs = 0;
static bool serverStarted = false;

WebServer server(HTTP_PORT);

bool relaysEnabled() {
  return JARVIS_ENABLE_RELAYS != 0;
}

const char *modeName() {
  return relaysEnabled() ? "live" : "simulation";
}

void applyRelayOutputs() {
  if (!relaysEnabled()) return;
  for (size_t i = 0; i < DEVICE_COUNT; ++i) {
    const bool on = deviceState[i];
    const bool activeLow = JARVIS_RELAY_ACTIVE_LOW != 0;
    digitalWrite(RELAY_PINS[i], activeLow ? (on ? LOW : HIGH) : (on ? HIGH : LOW));
  }
}

void setupRelayPins() {
  if (!relaysEnabled()) {
    Serial.println("Relay GPIOs: not driven (JARVIS_ENABLE_RELAYS=0).");
    return;
  }
  for (size_t i = 0; i < DEVICE_COUNT; ++i) {
    pinMode(RELAY_PINS[i], OUTPUT);
    const bool activeLow = JARVIS_RELAY_ACTIVE_LOW != 0;
    digitalWrite(RELAY_PINS[i], activeLow ? HIGH : LOW);
  }
  Serial.println("Relay GPIOs: ENABLED. All channels forced OFF at boot.");
}

void addCors() {
  server.sendHeader("Access-Control-Allow-Origin", "*");
  server.sendHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
  server.sendHeader("Access-Control-Allow-Headers", "Content-Type");
}

void sendJson(int status, const String &body) {
  addCors();
  server.send(status, "application/json", body);
}

void sendError(int status, const char *message) {
  JsonDocument response;
  response["ok"] = false;
  response["protocol"] = PROTOCOL;
  response["error"] = message;
  String body;
  serializeJson(response, body);
  sendJson(status, body);
}

int findDevice(const char *id) {
  if (id == nullptr) return -1;
  for (size_t i = 0; i < DEVICE_COUNT; ++i) {
    if (strcmp(id, DEVICE_IDS[i]) == 0) return static_cast<int>(i);
  }
  return -1;
}

void normalizeScene(char *out, size_t outSize, const char *in) {
  size_t i = 0;
  for (; in != nullptr && in[i] != '\0' && i + 1 < outSize; ++i) {
    out[i] = static_cast<char>(toupper(static_cast<unsigned char>(in[i])));
  }
  out[i] = '\0';
}

bool applyScene(const char *rawId) {
  char id[16];
  normalizeScene(id, sizeof(id), rawId);
  const bool known = strcmp(id, "STUDY") == 0 || strcmp(id, "THEATRE") == 0 ||
      strcmp(id, "NIGHT") == 0 || strcmp(id, "WELCOME") == 0;
  if (!known) return false;

  for (size_t i = 0; i < DEVICE_COUNT; ++i) deviceState[i] = false;

  if (strcmp(id, "STUDY") == 0) {
    deviceState[0] = true;  // light_1
    deviceState[2] = true;  // led_tube
    deviceState[3] = true;  // led_bulb
  } else if (strcmp(id, "THEATRE") == 0) {
    deviceState[3] = true;  // led_bulb
    deviceState[5] = true;  // tv_power
  } else if (strcmp(id, "WELCOME") == 0) {
    deviceState[0] = true;
    deviceState[1] = true;
    deviceState[2] = true;
    deviceState[3] = true;
  }
  // NIGHT: all off. Fan and water pump stay off in every scene.

  snprintf(activeScene, sizeof(activeScene), "%s", id);
  ++revision;
  lastChangeMs = millis();
  applyRelayOutputs();
  return true;
}

void fillDevices(JsonDocument &response) {
  response["ok"] = true;
  response["protocol"] = PROTOCOL;
  response["mode"] = modeName();
  response["relay_outputs_enabled"] = relaysEnabled();
  response["revision"] = revision;
  response["updated_ms"] = lastChangeMs;
  response["active_scene"] = activeScene;
  JsonArray devices = response["devices"].to<JsonArray>();
  for (size_t i = 0; i < DEVICE_COUNT; ++i) {
    JsonObject device = devices.add<JsonObject>();
    device["id"] = DEVICE_IDS[i];
    device["name"] = DEVICE_NAMES[i];
    device["on"] = deviceState[i];
    device["available"] = true;
    device["command_status"] = relaysEnabled() ? "relay" : "simulated";
    device["updated_at_ms"] = lastChangeMs;
  }
}

String makeDevicesJson() {
  JsonDocument response;
  fillDevices(response);
  String body;
  serializeJson(response, body);
  return body;
}

void handleHealth() {
  JsonDocument response;
  response["ok"] = true;
  response["protocol"] = PROTOCOL;
  response["mode"] = modeName();
  response["relay_outputs_enabled"] = relaysEnabled();
  response["wifi_connected"] = WiFi.status() == WL_CONNECTED;
  response["ip"] = WiFi.localIP().toString();
  response["revision"] = revision;
  String body;
  serializeJson(response, body);
  sendJson(200, body);
}

void handleDevicesGet() {
  sendJson(200, makeDevicesJson());
}

bool readJsonBody(JsonDocument &request) {
  DeserializationError error = deserializeJson(request, server.arg("plain"));
  return !error;
}

void applyDeviceToggle(const char *id, bool on) {
  const int index = findDevice(id);
  if (index < 0) {
    sendError(404, "Unknown device id");
    return;
  }
  if (deviceState[index] != on || strcmp(activeScene, "MANUAL") != 0) {
    deviceState[index] = on;
    snprintf(activeScene, sizeof(activeScene), "%s", "MANUAL");
    ++revision;
    lastChangeMs = millis();
    applyRelayOutputs();
  }
  sendJson(200, makeDevicesJson());
}

void handleDevicePost() {
  JsonDocument request;
  if (!readJsonBody(request) || !request["on"].is<bool>()) {
    sendError(400, "Expected JSON with boolean on");
    return;
  }
  String uri = server.uri();
  const int slash = uri.lastIndexOf('/');
  String idFromPath = slash >= 0 ? uri.substring(slash + 1) : "";
  const char *id = request["id"].is<const char *>() ? request["id"].as<const char *>() : idFromPath.c_str();
  if (id == nullptr || id[0] == '\0') {
    sendError(400, "Expected device id");
    return;
  }
  applyDeviceToggle(id, request["on"].as<bool>());
}

void handleScenesPost() {
  JsonDocument request;
  if (!readJsonBody(request)) {
    sendError(400, "Expected JSON body");
    return;
  }
  const char *scene = nullptr;
  if (request["scene"].is<const char *>()) scene = request["scene"];
  else if (request["id"].is<const char *>()) scene = request["id"];
  if (scene == nullptr) {
    sendError(400, "Expected JSON with scene");
    return;
  }
  if (!applyScene(scene)) {
    sendError(404, "Unknown scene id");
    return;
  }
  sendJson(200, makeDevicesJson());
}

void handleSensors() {
  JsonDocument response;
  response["ok"] = true;
  response["protocol"] = PROTOCOL;
  response["dht_available"] = false;
  response["temperature_c"] = nullptr;
  response["humidity_pct"] = nullptr;
  response["microphone"] = "Not connected";
  response["inmp441"] = "Not connected";
  response["updated_label"] = "No sensor board reporting";
  String body;
  serializeJson(response, body);
  sendJson(200, body);
}

void handleSystem() {
  JsonDocument response;
  response["ok"] = true;
  response["protocol"] = PROTOCOL;
  response["controller"] = "ESP32 relay board";
  response["board"] = "ESP32";
  response["network"] = WiFi.SSID();
  response["wifi"] = WiFi.SSID();
  response["address"] = WiFi.localIP().toString();
  response["ip"] = WiFi.localIP().toString();
  response["mock"] = !relaysEnabled();
  response["mock_mode"] = !relaysEnabled();
  response["mode"] = modeName();
  response["relay_outputs_enabled"] = relaysEnabled();
  response["revision"] = revision;
  response["active_scene"] = activeScene;
  response["detail"] = relaysEnabled()
      ? "Live relay outputs follow HTTP JSON state"
      : "Software simulation. Set JARVIS_ENABLE_RELAYS 1 after wiring is verified.";
  String body;
  serializeJson(response, body);
  sendJson(200, body);
}

void handleOptions() {
  addCors();
  server.send(204);
}

void registerRoutes() {
  server.on("/health", HTTP_GET, handleHealth);
  server.on("/devices", HTTP_GET, handleDevicesGet);
  server.on("/devices", HTTP_POST, handleDevicePost);
  server.on("/scenes", HTTP_POST, handleScenesPost);
  server.on("/sensors", HTTP_GET, handleSensors);
  server.on("/system", HTTP_GET, handleSystem);
  for (size_t i = 0; i < DEVICE_COUNT; ++i) {
    server.on(DEVICE_PATHS[i], HTTP_POST, handleDevicePost);
    server.on(DEVICE_PATHS[i], HTTP_OPTIONS, handleOptions);
  }
  server.on("/health", HTTP_OPTIONS, handleOptions);
  server.on("/devices", HTTP_OPTIONS, handleOptions);
  server.on("/scenes", HTTP_OPTIONS, handleOptions);
  server.on("/sensors", HTTP_OPTIONS, handleOptions);
  server.on("/system", HTTP_OPTIONS, handleOptions);
  server.onNotFound([]() {
    if (server.method() == HTTP_OPTIONS) {
      handleOptions();
      return;
    }
    sendError(404, "Unknown route");
  });
}

void maintainWifi() {
  const uint32_t now = millis();
  if (WiFi.status() != WL_CONNECTED) {
    if (serverStarted) {
      server.stop();
      MDNS.end();
      serverStarted = false;
      Serial.println("Wi-Fi lost; HTTP API paused.");
    }
    if (now - lastWifiAttemptMs >= WIFI_RETRY_MS) {
      lastWifiAttemptMs = now;
      Serial.println("Connecting to Wi-Fi...");
      WiFi.begin(JARVIS_WIFI_SSID, JARVIS_WIFI_PASSWORD);
    }
    return;
  }

  if (!serverStarted) {
    server.begin();
    MDNS.begin("jarvis-controller");
    serverStarted = true;
    Serial.println("JARVIS HTTP JSON API ready on port 80.");
    Serial.print("Phone URL: http://");
    Serial.println(WiFi.localIP());
    Serial.println("mDNS: http://jarvis-controller.local");
    Serial.println("GET /health  GET /devices  POST /devices/{id}  POST /scenes  GET /sensors  GET /system");
    Serial.print("Relays: ");
    Serial.println(relaysEnabled() ? "ENABLED" : "DISABLED (simulation)");
  }
}

void setup() {
  Serial.begin(115200);
  delay(250);
  Serial.println();
  Serial.println("JARVIS ESP32 relay controller");
  Serial.println("Protocol: jarvis-home/1");
  setupRelayPins();
  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(true);
  registerRoutes();
  lastWifiAttemptMs = millis() - WIFI_RETRY_MS;
  maintainWifi();
}

void loop() {
  maintainWifi();
  if (serverStarted) server.handleClient();
  delay(2);
}
