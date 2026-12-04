# JARVIS firmware — phone, TFT, and relay board

The ESP32 relay board is the HTTP JSON state authority. The Redmi 12C app and the ESP32-S3 2.8" TFT both talk to it on the home Wi-Fi. Poll interval is 3 seconds after `/health` succeeds.

## Protocol

| Path | Method | Body |
|---|---|---|
| `/health` | GET | — |
| `/devices` | GET | — |
| `/devices/{id}` | POST | `{"id","on","source"}` |
| `/scenes` | POST | `{"scene":"STUDY","source"}` |
| `/sensors` | GET | — |
| `/system` | GET | — |

Device IDs: `light_1`, `light_2`, `led_tube`, `led_bulb`, `fan`, `tv_power`, `water_pump`.

Scenes: `STUDY`, `THEATRE`, `NIGHT`, `WELCOME`. Fan and water pump stay off in every scene.

In the phone app, leave the controller URL blank until Serial Monitor prints the ESP32 IP. Then enter `http://THAT_IP` (no assumed address).

## Boards

1. **Relay controller** — Arduino IDE board: **ESP32 Dev Module**. Sketch: `ControllerESP32/ControllerESP32.ino`. Default relay GPIOs (active-low modules): 16, 17, 18, 19, 21, 22, 23. `JARVIS_ENABLE_RELAYS` starts at **0** so a first flash cannot switch mains. Set it to `1` in `wifi_config.h` only after the IP is verified and the wiring matches those pins.
2. **TFT client** — Arduino IDE board matching the N16R8 ESP32-S3. Sketch: `TFT_ESP32S3/JARVIS_TFT_ESP32S3/JARVIS_TFT_ESP32S3.ino`. Put the controller IP in that folder's `wifi_config.h`. Display pins match the 2.8" ST7789 + XPT2046 panel already in use.

Libraries: **ArduinoJson 7**, **Adafruit GFX**, **Adafruit ST7735 and ST7789**.

## Upload order

1. Edit both `wifi_config.h` files (Wi-Fi name/password). Keep `JARVIS_CONTROLLER_HOST` empty until the controller prints its IP.
2. Upload the controller. Serial 115200. Copy the IP.
3. Put that IP into the TFT `wifi_config.h` and upload the TFT.
4. On the phone, System tab: `http://<controller-ip>` then Connect. The app, TFT, and relays then share one state.

MQTT 3.1.1 (QoS 1, retained) can be added later on Kali/Mosquitto when more boards join. Bluetooth remains a same-room fallback. This build uses HTTP JSON because the phone, TFT, and controller already share that model.
