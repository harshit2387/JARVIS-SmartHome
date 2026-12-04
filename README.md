# JARVIS Smart Home

A complete local-network smart home control system built around three synchronized components:

1. **Android App (Kotlin + Jetpack Compose)** — Phone control surface with built-in **Simulation mode** and **Live HTTP JSON** controller mode.
2. **ESP32 Relay Controller** — Authoritative HTTP JSON server (`jarvis-home/1`) managing 7 relay channels and scenes over Wi-Fi + mDNS (`jarvis-controller.local`).
3. **ESP32-S3 2.8" Touch TFT Client** — Wall/desk touch panel (ST7789 + XPT2046) that stays synchronized with the phone app and relay board every 3 seconds.

---

## Screenshots (Android App — Simulation Mode)

| Home | Devices | Scenes |
| :---: | :---: | :---: |
| ![Home screen](docs/screenshots/home.png) | ![Devices screen](docs/screenshots/devices.png) | ![Scenes screen](docs/screenshots/scenes.png) |

| Sensors | System & Link |
| :---: | :---: |
| ![Sensors screen](docs/screenshots/sensors.png) | ![System screen](docs/screenshots/system.png) |

---

## How It Works

### 1. System Architecture

The **ESP32 Relay Controller** is the single source of truth on your home Wi-Fi network. Both the **Android app** and the **ESP32-S3 TFT panel** act as stateless clients that send commands to the controller and poll its state every **3 seconds**.

```mermaid
flowchart LR
    Phone["Android App (Redmi 12C / Emulator)"]
    TFT["ESP32-S3 2.8&quot; Touch TFT"]
    ESP["ESP32 Relay Controller<br/>HTTP :80 + mDNS"]
    Relays["7-Channel Relay Module<br/>(Active-Low GPIOs)"]

    Phone <-->|"HTTP JSON (3s poll)"| ESP
    TFT <-->|"HTTP JSON (3s poll)"| ESP
    ESP -->|"Digital I/O<br/>(when JARVIS_ENABLE_RELAYS=1)"| Relays
```

### 2. Startup & Simulation Mode (Safety First)

- **Android App:** Always boots into **`SIMULATION`** mode (`remoteEnabled = false` in `JarvisViewModel`). All toggles and scenes run locally inside `MockHome` and `SceneEngine` with no hardware side effects.
- **ESP32 Controller:** Ships with `JARVIS_ENABLE_RELAYS 0` in `wifi_config.example.h`, so the board runs the full HTTP JSON API and tracks state in memory without driving GPIO pins until you verify wiring and enable relays (`JARVIS_ENABLE_RELAYS 1`).

### 3. Command & Confirmation Flow (No Fake State)

Neither the Android app nor the TFT panel assumes a command succeeded before hardware confirms it:

1. **Connect & Health Check (`System` tab):** Entering `http://<controller-ip>` or `http://jarvis-controller.local` and tapping **Test and connect** sends `GET /health`. Only if `200 OK` is returned does the app switch to `ONLINE` and start the 3-second polling loop.
2. **Toggle / Scene Request:**
   - Tapping a device switch sends `POST /devices/{id}` with `{"id": "<id>", "on": true|false, "source": "android" | "tft"}`.
   - Tapping a scene sends `POST /scenes` with `{"scene": "<SCENE>", "source": "android" | "tft"}`.
3. **Controller Execution:** `ControllerESP32.ino` validates the ID/scene, updates `deviceState[7]`, increments `revision`, drives the relay GPIOs (if `JARVIS_ENABLE_RELAYS == 1`), and returns the updated device list.
4. **Confirmed UI Update:**
   - The Android app performs a fresh `GET /devices` read (`refresh()`) after a successful command before updating the cards.
   - If any request fails or times out, the app transitions to `OFFLINE` and preserves the last confirmed device states.
5. **Cross-Device Sync:** Because both the phone app and the ESP32-S3 TFT poll `/devices` every **3 seconds**, toggling a light from the phone updates the TFT screen, and tapping the TFT updates the phone.

---

## HTTP JSON Protocol (`jarvis-home/1`)

| Endpoint | Method | Request Body | Response |
| :--- | :--- | :--- | :--- |
| `/health` | `GET` | — | Controller health, mode (`simulation`/`live`), Wi-Fi IP, and `revision` |
| `/devices` | `GET` | — | Full list of 7 devices (`id`, `name`, `on`, `available`, `command_status`, `updated_at_ms`), `active_scene`, and `revision` |
| `/devices/{id}` | `POST` | `{"id": "light_1", "on": true, "source": "android"}` | Updated `/devices` payload |
| `/scenes` | `POST` | `{"scene": "STUDY", "source": "android"}` | Updated `/devices` payload |
| `/sensors` | `GET` | — | DHT22 temperature/humidity & microphone/INMP441 status |
| `/system` | `GET` | — | Board info, Wi-Fi SSID, IP address, `mock_mode`, and status detail |

### Example `GET /devices` Response

```json
{
  "ok": true,
  "protocol": "jarvis-home/1",
  "mode": "simulation",
  "relay_outputs_enabled": false,
  "revision": 4,
  "updated_ms": 18420,
  "active_scene": "STUDY",
  "devices": [
    { "id": "light_1", "name": "Light 1", "on": true, "available": true, "command_status": "simulated", "updated_at_ms": 18420 },
    { "id": "light_2", "name": "Light 2", "on": false, "available": true, "command_status": "simulated", "updated_at_ms": 18420 }
  ]
}
```

---

## Logical Devices & Scenes

### Devices (7 Channels)

| Index | Device ID | Display Name | Default ESP32 Relay GPIO |
| :---: | :--- | :--- | :---: |
| 0 | `light_1` | Light 1 | `GPIO 16` |
| 1 | `light_2` | Light 2 | `GPIO 17` |
| 2 | `led_tube` | LED Tube | `GPIO 18` |
| 3 | `led_bulb` | LED Bulb | `GPIO 19` |
| 4 | `fan` | Fan | `GPIO 21` |
| 5 | `tv_power` | TV Power | `GPIO 22` |
| 6 | `water_pump` | Water Pump | `GPIO 23` |

### Scenes

| Scene ID | Devices Turned ON | Safety Rule |
| :--- | :--- | :--- |
| `STUDY` | `light_1`, `led_tube`, `led_bulb` | `fan`, `tv_power`, `water_pump` stay **OFF** |
| `THEATRE` | `led_bulb`, `tv_power` | Room lights, `fan`, `water_pump` stay **OFF** |
| `WELCOME` | `light_1`, `light_2`, `led_tube`, `led_bulb` | `fan`, `tv_power`, `water_pump` stay **OFF** |
| `NIGHT` | *(none)* | Every device **OFF** |

---

## Hardware Pinout

### ESP32 Relay Controller (`ESP32 Dev Module`)
- Relay channels: GPIOs **16, 17, 18, 19, 21, 22, 23** (configured in `firmware/ControllerESP32/wifi_config.example.h`).
- Active-low by default (`JARVIS_RELAY_ACTIVE_LOW 1`). All channels are forced OFF on boot when `JARVIS_ENABLE_RELAYS` is `1`.

### ESP32-S3 N16R8 + 2.8" ST7789 TFT + XPT2046 Touch

| Signal | ESP32-S3 GPIO | Signal | ESP32-S3 GPIO |
| :--- | :---: | :--- | :---: |
| `TFT_CS` | `10` | `TOUCH_IRQ` | `7` |
| `TFT_DC` | `9` | `TOUCH_CLK` | `6` |
| `TFT_RST` | `14` | `TOUCH_DIN` | `4` |
| `TFT_SCK` | `12` | `TOUCH_DO` | `5` |
| `TFT_MISO` | `13` | `TOUCH_CS` | `16` |
| `TFT_MOSI` | `11` | | |

---

## Project Structure

```text
JARVIS-SmartHome/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/java/com/jarvis/smarthome/
│       │   ├── MainActivity.kt              # Edge-to-edge Compose host & 5-tab navigation
│       │   ├── JarvisViewModel.kt           # StateFlow UI state, simulation/HTTP switching, 3s polling
│       │   ├── data/
│       │   │   ├── HttpSmartHomeClient.kt   # OkHttp JSON client for jarvis-home/1 endpoints
│       │   │   ├── MockHome.kt              # Thread-safe in-memory simulation home
│       │   │   ├── SceneEngine.kt           # Deterministic scene rules
│       │   │   └── SettingsStore.kt         # SharedPreferences persistence for URL/paths
│       │   ├── model/Models.kt              # SmartDevice, SceneId, SensorSnapshot, SystemInfo, AppSettings
│       │   └── ui/
│       │       ├── Theme.kt                 # Navy & Gold Material 3 palette
│       │       ├── Components.kt            # JarvisMark, LinkPill, Panel, Banner, DeviceGlyph, TabBar
│       │       └── Screens.kt               # HomePage, DevicesPage, ScenesPage, SensorsPage, SystemPage
│       └── test/java/com/jarvis/smarthome/
│           └── SceneEngineTest.kt           # Unit tests for SceneEngine
├── firmware/
│   ├── README.md                            # Firmware upload order & library list
│   ├── ControllerESP32/
│   │   ├── ControllerESP32.ino              # ESP32 HTTP JSON authority + relay control
│   │   └── wifi_config.example.h            # Template for Wi-Fi credentials & relay pins
│   └── TFT_ESP32S3/JARVIS_TFT_ESP32S3/
│       ├── JARVIS_TFT_ESP32S3.ino           # ESP32-S3 ST7789 + XPT2046 touch client
│       └── wifi_config.example.h            # Template for Wi-Fi credentials & controller IP
└── docs/screenshots/                        # Android app screenshots
```

---

## Setup & Usage

### 1. Flash the ESP32 & ESP32-S3 Firmware

Install these libraries in **Arduino IDE**:
- **ArduinoJson** (v7)
- **Adafruit GFX Library**
- **Adafruit ST7735 and ST7789 Library**

Then:
1. Copy `firmware/ControllerESP32/wifi_config.example.h` to `firmware/ControllerESP32/wifi_config.h` and enter your Wi-Fi SSID/password (keep `JARVIS_ENABLE_RELAYS 0` for the first test).
2. Flash `ControllerESP32.ino` to your **ESP32 Dev Module** and open Serial Monitor at `115200` baud to copy the printed IP address.
3. Copy `firmware/TFT_ESP32S3/JARVIS_TFT_ESP32S3/wifi_config.example.h` to `wifi_config.h`, enter the same Wi-Fi credentials and set `JARVIS_CONTROLLER_HOST` to the controller's IP, then flash `JARVIS_TFT_ESP32S3.ino` to your **ESP32-S3** board.
4. Only after verifying wiring and IP communication, set `#define JARVIS_ENABLE_RELAYS 1` in `ControllerESP32/wifi_config.h` and re-flash.

> `**/wifi_config.h` is gitignored so your Wi-Fi credentials are never committed.

### 2. Run the Android App

- **Requirements:** Android 9.0+ (`minSdk = 28`), JDK 11–23 for Gradle 8.13.
- **Physical Phone (e.g., Redmi 12C):**
  1. Enable **Developer options** → **USB debugging** and **Install via USB**.
  2. Connect via USB (or Wireless Debugging), select the phone in Android Studio, and click **Run**.
  3. Open the **System** tab, enter `http://<controller-ip>` (or tap **Sync with relay controller** for `http://jarvis-controller.local`), and tap **Test and connect**.
- **Android Emulator:** Runs immediately in **Simulation mode** without needing hardware.

### 3. Build & Unit Tests

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
