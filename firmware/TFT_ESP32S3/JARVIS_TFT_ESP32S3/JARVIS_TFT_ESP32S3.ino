#include <Arduino.h>
#include <SPI.h>
#include <WiFi.h>
#include <WiFiClient.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>
#include <Adafruit_GFX.h>
#include <Adafruit_ST7789.h>
#include <ctype.h>
#include <string.h>

#include "wifi_config.h"

// ESP32-S3 N16R8 + ST7789 240x320 2.8" with XPT2046 touch.
#define TFT_CS   10
#define TFT_DC    9
#define TFT_RST  14
#define TFT_SCK  12
#define TFT_MISO 13
#define TFT_MOSI 11

#define TOUCH_IRQ 7
#define TOUCH_CLK 6
#define TOUCH_DIN 4
#define TOUCH_DO  5
#define TOUCH_CS 16

#define RAW_X_MIN 180
#define RAW_X_MAX 1900
#define RAW_Y_MIN 120
#define RAW_Y_MAX 1900

#define BG       0x0841
#define PANEL    0x10A2
#define GOLD     0xFEA0
#define WHITE    0xFFFF
#define GREEN    0x07E0
#define GREY     0x8410
#define RED      0xF800

static constexpr char PROTOCOL[] = "jarvis-home/1";
static constexpr uint32_t WIFI_RETRY_MS = 5000;
static constexpr uint32_t STATE_POLL_MS = 3000;

Adafruit_ST7789 tft(TFT_CS, TFT_DC, TFT_RST);

int SW = 320;
int SH = 240;

enum Page { HOME, DEVICES, SCENES, SYSTEM };
Page currentPage = HOME;

const char *deviceIds[7] = {
  "light_1", "light_2", "led_tube", "led_bulb", "fan", "tv_power", "water_pump"
};
const char *deviceNames[7] = {
  "Light 1", "Light 2", "LED Tube", "LED Bulb", "Fan", "TV Power", "Water Pump"
};
const char *sceneIds[4] = {"STUDY", "THEATRE", "NIGHT", "WELCOME"};
const char *sceneNames[4] = {"Study", "Theatre", "Night", "Welcome"};

bool deviceState[7] = {false, false, false, false, false, false, false};
bool controllerOnline = false;
bool relaysLive = false;
bool touchLatched = false;
String activeScene = "MANUAL";
String lastNetworkMessage = "Waiting for Wi-Fi";
uint32_t controllerRevision = 0;
uint32_t lastWifiAttemptMs = 0;
uint32_t lastStatePollMs = 0;

void drawCurrentPage();

int deviceIndexForId(const char *id) {
  if (id == nullptr) return -1;
  for (int i = 0; i < 7; ++i) {
    if (strcmp(id, deviceIds[i]) == 0) return i;
  }
  return -1;
}

bool applyDevicesJson(const String &payload, bool &stateChanged) {
  JsonDocument response;
  DeserializationError error = deserializeJson(response, payload);
  if (error) {
    lastNetworkMessage = "Invalid JSON from controller";
    return false;
  }
  if (response["ok"] != true) {
    lastNetworkMessage = response["error"] | "Controller rejected request";
    return false;
  }
  if (response["protocol"].is<const char *>() && response["protocol"] != PROTOCOL) {
    lastNetworkMessage = "Protocol mismatch";
    return false;
  }

  stateChanged = false;
  JsonArray devices = response["devices"].as<JsonArray>();
  if (devices.isNull()) {
    lastNetworkMessage = "No devices array";
    return false;
  }
  for (JsonObject device : devices) {
    const char *id = device["id"] | "";
    int index = deviceIndexForId(id);
    if (index < 0 || !device["on"].is<bool>()) continue;
    bool value = device["on"].as<bool>();
    if (deviceState[index] != value) {
      deviceState[index] = value;
      stateChanged = true;
    }
  }

  if (response["active_scene"].is<const char *>()) {
    String nextScene = response["active_scene"].as<const char *>();
    nextScene.toUpperCase();
    if (activeScene != nextScene) {
      activeScene = nextScene;
      stateChanged = true;
    }
  }
  uint32_t nextRevision = response["revision"] | 0;
  if (controllerRevision != nextRevision) {
    controllerRevision = nextRevision;
    stateChanged = true;
  }
  bool nextLive = response["relay_outputs_enabled"] | false;
  if (relaysLive != nextLive) {
    relaysLive = nextLive;
    stateChanged = true;
  }

  controllerOnline = true;
  lastNetworkMessage = "State synchronized";
  return true;
}

String controllerUrl(const String &path) {
  return String("http://") + JARVIS_CONTROLLER_HOST + ":" +
         String(JARVIS_CONTROLLER_PORT) + path;
}

bool fetchControllerState(bool redrawWhenChanged) {
  bool wasOnline = controllerOnline;
  if (WiFi.status() != WL_CONNECTED || strlen(JARVIS_CONTROLLER_HOST) == 0) {
    controllerOnline = false;
    lastNetworkMessage = WiFi.status() == WL_CONNECTED
        ? "Set controller IP in wifi_config.h" : "Wi-Fi unavailable";
    if (redrawWhenChanged && wasOnline != controllerOnline) drawCurrentPage();
    return false;
  }

  WiFiClient client;
  HTTPClient http;
  http.setConnectTimeout(800);
  http.setTimeout(1200);
  if (!http.begin(client, controllerUrl("/devices"))) {
    controllerOnline = false;
    lastNetworkMessage = "Could not start HTTP request";
    if (redrawWhenChanged && wasOnline != controllerOnline) drawCurrentPage();
    return false;
  }

  int status = http.GET();
  if (status != HTTP_CODE_OK) {
    controllerOnline = false;
    lastNetworkMessage = status > 0 ? "Controller HTTP " + String(status) : "Controller unreachable";
    http.end();
    if (redrawWhenChanged && wasOnline != controllerOnline) drawCurrentPage();
    return false;
  }

  String payload = http.getString();
  http.end();
  bool changed = false;
  bool ok = applyDevicesJson(payload, changed);
  if (!ok) controllerOnline = false;
  if (redrawWhenChanged && (changed || wasOnline != controllerOnline)) drawCurrentPage();
  return ok;
}

bool postControllerJson(const String &path, const String &body) {
  if (WiFi.status() != WL_CONNECTED || !controllerOnline || strlen(JARVIS_CONTROLLER_HOST) == 0) {
    controllerOnline = false;
    lastNetworkMessage = "Controller offline; command not sent";
    return false;
  }

  WiFiClient client;
  HTTPClient http;
  http.setConnectTimeout(800);
  http.setTimeout(1200);
  if (!http.begin(client, controllerUrl(path))) {
    lastNetworkMessage = "Could not start HTTP request";
    controllerOnline = false;
    return false;
  }
  http.addHeader("Content-Type", "application/json");
  int status = http.POST(body);
  if (status != HTTP_CODE_OK) {
    controllerOnline = false;
    lastNetworkMessage = status > 0 ? "Command rejected: HTTP " + String(status) : "Controller unreachable";
    http.end();
    return false;
  }

  String payload = http.getString();
  http.end();
  bool changed = false;
  if (!applyDevicesJson(payload, changed)) {
    controllerOnline = false;
    return false;
  }
  return true;
}

void sendDeviceCommand(int index) {
  if (index < 0 || index >= 7) return;
  JsonDocument request;
  request["id"] = deviceIds[index];
  request["on"] = !deviceState[index];
  request["source"] = "tft";
  String body;
  serializeJson(request, body);
  postControllerJson(String("/devices/") + deviceIds[index], body);
  drawCurrentPage();
}

void sendSceneCommand(int index) {
  if (index < 0 || index >= 4) return;
  JsonDocument request;
  request["scene"] = sceneIds[index];
  request["source"] = "tft";
  String body;
  serializeJson(request, body);
  postControllerJson("/scenes", body);
  drawCurrentPage();
}

uint16_t readTouchChannel(uint8_t command) {
  uint16_t value = 0;
  digitalWrite(TOUCH_CS, LOW);
  for (int i = 7; i >= 0; --i) {
    digitalWrite(TOUCH_CLK, LOW);
    digitalWrite(TOUCH_DIN, (command >> i) & 1);
    digitalWrite(TOUCH_CLK, HIGH);
  }
  digitalWrite(TOUCH_CLK, LOW);
  for (int i = 0; i < 12; ++i) {
    digitalWrite(TOUCH_CLK, HIGH);
    value <<= 1;
    if (digitalRead(TOUCH_DO)) value |= 1;
    digitalWrite(TOUCH_CLK, LOW);
  }
  digitalWrite(TOUCH_CS, HIGH);
  return value;
}

void drawHeader(const char *subtitle) {
  tft.fillRect(0, 0, SW, 36, PANEL);
  tft.setTextSize(2);
  tft.setTextColor(GOLD);
  tft.setCursor(9, 9);
  tft.print("JARVIS");

  tft.setTextSize(1);
  tft.setTextColor(WHITE);
  int textWidth = strlen(subtitle) * 6;
  tft.setCursor(SW - textWidth - 16, 14);
  tft.print(subtitle);
  tft.fillCircle(SW - 7, 18, 3, controllerOnline ? GREEN : RED);
  tft.drawFastHLine(0, 36, SW, GOLD);
}

void drawPageTitle(const char *title) {
  tft.setTextSize(1);
  tft.setTextColor(GOLD);
  tft.setCursor(10, 43);
  tft.print(title);
}

void drawButton(int x, int y, int w, int h, const char *label, uint16_t borderColor = GOLD) {
  tft.fillRoundRect(x, y, w, h, 7, PANEL);
  tft.drawRoundRect(x, y, w, h, 7, borderColor);
  tft.setTextSize(1);
  tft.setTextColor(WHITE);
  int16_t x1, y1;
  uint16_t tw, th;
  tft.getTextBounds(label, 0, 0, &x1, &y1, &tw, &th);
  tft.setCursor(x + (w - tw) / 2, y + (h - th) / 2);
  tft.print(label);
}

void drawNavigation() {
  const char *labels[4] = {"HOME", "DEVICES", "SCENES", "SYSTEM"};
  int margin = 5;
  int gap = 3;
  int navY = SH - 31;
  int buttonW = (SW - 2 * margin - 3 * gap) / 4;
  tft.fillRect(0, navY - 4, SW, SH - navY + 4, BG);
  for (int i = 0; i < 4; ++i) {
    int x = margin + i * (buttonW + gap);
    uint16_t border = (static_cast<int>(currentPage) == i) ? GREEN : GOLD;
    tft.fillRoundRect(x, navY, buttonW, 25, 5, PANEL);
    tft.drawRoundRect(x, navY, buttonW, 25, 5, border);
    tft.setTextSize(1);
    tft.setTextColor(WHITE);
    int textWidth = strlen(labels[i]) * 6;
    tft.setCursor(x + (buttonW - textWidth) / 2, navY + 9);
    tft.print(labels[i]);
  }
}

void drawHome() {
  tft.fillScreen(BG);
  drawHeader("HOME");
  int panelY = 53;
  int panelH = SH < 260 ? 58 : 78;
  tft.fillRoundRect(10, panelY, SW - 20, panelH, 8, PANEL);
  tft.drawRoundRect(10, panelY, SW - 20, panelH, 8, controllerOnline ? GREEN : GOLD);
  tft.setTextSize(1);
  tft.setTextColor(controllerOnline ? GREEN : GOLD);
  tft.setCursor(20, panelY + 10);
  tft.print(controllerOnline ? "SYNCED WITH PHONE + RELAY BOARD" : "WAITING FOR CONTROLLER");
  tft.setTextColor(WHITE);
  tft.setCursor(20, panelY + 30);
  tft.print(controllerOnline ? "HTTP JSON poll 3s" : "Same Wi-Fi as the phone");

  int buttonY = panelY + panelH + 12;
  int buttonH = SH < 260 ? 37 : 45;
  if (SW >= SH) {
    int buttonW = (SW - 30) / 2;
    drawButton(10, buttonY, buttonW, buttonH, "DEVICES");
    drawButton(20 + buttonW, buttonY, buttonW, buttonH, "SCENES");
  } else {
    drawButton(15, buttonY, SW - 30, buttonH, "DEVICES");
    drawButton(15, buttonY + buttonH + 9, SW - 30, buttonH, "SCENES");
  }

  int active = 0;
  for (int i = 0; i < 7; ++i) if (deviceState[i]) ++active;
  tft.setTextSize(1);
  tft.setTextColor(WHITE);
  tft.setCursor(15, SH - 48);
  tft.print("Devices on: ");
  tft.print(active);
  drawNavigation();
}

void drawDevices() {
  tft.fillScreen(BG);
  drawHeader("DEVICES");
  drawPageTitle(controllerOnline ? "TAP TO TOGGLE  |  SHARED WITH PHONE" : "OFFLINE - COMMANDS NOT SENT");
  int margin = 10;
  int gap = 8;
  int cardW = (SW - 2 * margin - gap) / 2;
  int cardH = SH < 260 ? 30 : 40;
  int startY = 59;
  for (int i = 0; i < 7; ++i) {
    int col = i % 2;
    int row = i / 2;
    int x = margin + col * (cardW + gap);
    int y = startY + row * (cardH + 7);
    char label[32];
    snprintf(label, sizeof(label), "%s: %s", deviceNames[i], deviceState[i] ? "ON" : "OFF");
    drawButton(x, y, cardW, cardH, label, deviceState[i] ? GREEN : GOLD);
  }
  drawNavigation();
}

void drawScenes() {
  tft.fillScreen(BG);
  drawHeader("SCENES");
  drawPageTitle(controllerOnline ? "STUDY THEATRE NIGHT WELCOME" : "OFFLINE - COMMANDS NOT SENT");
  int margin = 12;
  int gap = 10;
  int buttonW = (SW - 2 * margin - gap) / 2;
  int buttonH = SH < 260 ? 42 : 62;
  int startY = 65;
  for (int i = 0; i < 4; ++i) {
    int col = i % 2;
    int row = i / 2;
    int x = margin + col * (buttonW + gap);
    int y = startY + row * (buttonH + 12);
    drawButton(x, y, buttonW, buttonH, sceneNames[i], activeScene == sceneIds[i] ? GREEN : GOLD);
  }
  drawNavigation();
}

void drawSystem() {
  tft.fillScreen(BG);
  drawHeader("SYSTEM");
  drawPageTitle("HTTP JSON LINK");
  char ipLine[40];
  if (WiFi.status() == WL_CONNECTED) {
    snprintf(ipLine, sizeof(ipLine), "Wi-Fi IP: %s", WiFi.localIP().toString().c_str());
  } else {
    snprintf(ipLine, sizeof(ipLine), "Wi-Fi: Not connected");
  }
  String controllerLine = String("Controller: ") + (controllerOnline ? "Online" : "Offline");
  String revisionLine = String("Revision: ") + String(controllerRevision);
  String hostLine = String("Host: ") + (JARVIS_CONTROLLER_HOST[0] ? JARVIS_CONTROLLER_HOST : "not set");
  const char *lines[8] = {
    "Board: ESP32-S3 ST7789 2.8",
    ipLine,
    hostLine.c_str(),
    controllerLine.c_str(),
    revisionLine.c_str(),
    lastNetworkMessage.c_str(),
    relaysLive ? "Relays: LIVE" : "Relays: simulation",
    "Poll: 3 seconds"
  };
  int rowH = SH < 260 ? 16 : 23;
  int gap = SH < 260 ? 3 : 5;
  int y = 55;
  for (int i = 0; i < 8; ++i) {
    tft.fillRoundRect(10, y, SW - 20, rowH, 4, PANEL);
    tft.setTextSize(1);
    tft.setTextColor((i == 6 && relaysLive) ? GREEN : WHITE);
    tft.setCursor(15, y + (rowH - 8) / 2);
    tft.print(lines[i]);
    y += rowH + gap;
  }
  drawNavigation();
}

void drawCurrentPage() {
  switch (currentPage) {
    case HOME: drawHome(); break;
    case DEVICES: drawDevices(); break;
    case SCENES: drawScenes(); break;
    case SYSTEM: drawSystem(); break;
  }
}

void handleTouch(int x, int y) {
  int margin = 5;
  int gap = 3;
  int navY = SH - 31;
  int navW = (SW - 2 * margin - 3 * gap) / 4;

  if (y >= navY) {
    for (int i = 0; i < 4; ++i) {
      int bx = margin + i * (navW + gap);
      if (x >= bx && x <= bx + navW) {
        currentPage = static_cast<Page>(i);
        drawCurrentPage();
        return;
      }
    }
    return;
  }

  if (currentPage == HOME) {
    int panelH = SH < 260 ? 58 : 78;
    int buttonY = 53 + panelH + 12;
    int buttonH = SH < 260 ? 37 : 45;
    if (SW >= SH) {
      int buttonW = (SW - 30) / 2;
      if (y >= buttonY && y <= buttonY + buttonH) {
        if (x >= 10 && x < 10 + buttonW) currentPage = DEVICES;
        else if (x >= 20 + buttonW && x < SW - 10) currentPage = SCENES;
        drawCurrentPage();
      }
    } else if (y >= buttonY && y <= buttonY + buttonH) {
      currentPage = DEVICES;
      drawCurrentPage();
    } else if (y >= buttonY + buttonH + 9 && y <= buttonY + 2 * buttonH + 9) {
      currentPage = SCENES;
      drawCurrentPage();
    }
    return;
  }

  if (currentPage == DEVICES) {
    int cardW = (SW - 28) / 2;
    int cardH = SH < 260 ? 30 : 40;
    int startY = 59;
    for (int i = 0; i < 7; ++i) {
      int bx = 10 + (i % 2) * (cardW + 8);
      int by = startY + (i / 2) * (cardH + 7);
      if (x >= bx && x <= bx + cardW && y >= by && y <= by + cardH) {
        sendDeviceCommand(i);
        return;
      }
    }
  } else if (currentPage == SCENES) {
    int margin2 = 12;
    int gap2 = 10;
    int buttonW = (SW - 2 * margin2 - gap2) / 2;
    int buttonH = SH < 260 ? 42 : 62;
    int startY = 65;
    for (int i = 0; i < 4; ++i) {
      int bx = margin2 + (i % 2) * (buttonW + gap2);
      int by = startY + (i / 2) * (buttonH + 12);
      if (x >= bx && x <= bx + buttonW && y >= by && y <= by + buttonH) {
        sendSceneCommand(i);
        return;
      }
    }
  }
}

void maintainWifi() {
  uint32_t now = millis();
  if (WiFi.status() != WL_CONNECTED) {
    bool wasOnline = controllerOnline;
    controllerOnline = false;
    if (wasOnline) drawCurrentPage();
    if (now - lastWifiAttemptMs >= WIFI_RETRY_MS) {
      lastWifiAttemptMs = now;
      WiFi.begin(JARVIS_WIFI_SSID, JARVIS_WIFI_PASSWORD);
      lastNetworkMessage = "Connecting to Wi-Fi";
    }
  }
}

void setup() {
  Serial0.begin(115200);
  pinMode(TFT_CS, OUTPUT);
  pinMode(TOUCH_CS, OUTPUT);
  pinMode(TOUCH_IRQ, INPUT_PULLUP);
  pinMode(TOUCH_CLK, OUTPUT);
  pinMode(TOUCH_DIN, OUTPUT);
  pinMode(TOUCH_DO, INPUT);
  digitalWrite(TFT_CS, HIGH);
  digitalWrite(TOUCH_CS, HIGH);
  digitalWrite(TOUCH_CLK, LOW);

  SPI.begin(TFT_SCK, TFT_MISO, TFT_MOSI, TFT_CS);
  tft.init(240, 320);
  tft.setRotation(2);
  SW = tft.width();
  SH = tft.height();

  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(true);
  lastWifiAttemptMs = millis() - WIFI_RETRY_MS;
  WiFi.begin(JARVIS_WIFI_SSID, JARVIS_WIFI_PASSWORD);

  Serial0.println();
  Serial0.println("JARVIS TFT client (ESP32-S3 2.8 ST7789)");
  Serial0.printf("Screen: %d x %d\n", SW, SH);
  Serial0.println("Protocol: jarvis-home/1  poll 3000 ms");
  Serial0.print("Controller host: ");
  Serial0.println(JARVIS_CONTROLLER_HOST[0] ? JARVIS_CONTROLLER_HOST : "not configured");
  drawCurrentPage();
}

void loop() {
  maintainWifi();
  if (millis() - lastStatePollMs >= STATE_POLL_MS) {
    lastStatePollMs = millis();
    fetchControllerState(true);
  }

  if (digitalRead(TOUCH_IRQ) == LOW && !touchLatched) {
    touchLatched = true;
    digitalWrite(TFT_CS, HIGH);
    SPI.end();
    uint16_t rawY = readTouchChannel(0x90);
    uint16_t rawX = readTouchChannel(0xD0);
    SPI.begin(TFT_SCK, TFT_MISO, TFT_MOSI, TFT_CS);

    if (rawX > 100 && rawX < 4000 && rawY > 100 && rawY < 4000) {
      int touchX = map(rawX, RAW_X_MIN, RAW_X_MAX, 0, SW - 1);
      int touchY = map(rawY, RAW_Y_MAX, RAW_Y_MIN, 0, SH - 1);
      touchX = constrain(SW - 1 - touchX, 0, SW - 1);
      touchY = constrain(SH - 1 - touchY, 0, SH - 1);
      Serial0.printf("Touch raw=(%u,%u) screen=(%d,%d)\n", rawX, rawY, touchX, touchY);
      handleTouch(touchX, touchY);
    }
  }

  if (digitalRead(TOUCH_IRQ) == HIGH) touchLatched = false;
  delay(5);
}
