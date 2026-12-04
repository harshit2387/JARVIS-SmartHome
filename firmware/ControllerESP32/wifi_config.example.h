#pragma once

// Copy to wifi_config.h on this PC. Do not share wifi_config.h.
#define JARVIS_WIFI_SSID "YOUR_WIFI_NAME"
#define JARVIS_WIFI_PASSWORD "YOUR_WIFI_PASSWORD"

// 0 = software state only (GPIO not driven). 1 = drive the 7 relay pins.
#define JARVIS_ENABLE_RELAYS 0
#define JARVIS_RELAY_ACTIVE_LOW 1

// ESP32 DevKit-safe GPIOs for a 7-channel relay module.
#define JARVIS_PIN_LIGHT_1 16
#define JARVIS_PIN_LIGHT_2 17
#define JARVIS_PIN_LED_TUBE 18
#define JARVIS_PIN_LED_BULB 19
#define JARVIS_PIN_FAN 21
#define JARVIS_PIN_TV_POWER 22
#define JARVIS_PIN_WATER_PUMP 23
