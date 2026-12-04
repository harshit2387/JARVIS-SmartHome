package com.jarvis.smarthome.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class SceneId(val wire: String, val title: String, val detail: String) {
    STUDY("STUDY", "Study", "Desk light, tube, and bulb on. Entertainment and pump stay off."),
    THEATRE("THEATRE", "Theatre", "Accent bulb and TV power on. Room lights stay off."),
    NIGHT("NIGHT", "Night", "Every logical device off."),
    WELCOME("WELCOME", "Welcome", "Entry lights, tube, and bulb on. TV, fan, and pump stay off.")
}

enum class LinkStatus { SIMULATION, CHECKING, ONLINE, OFFLINE }

data class SmartDevice(
    val id: String,
    val name: String,
    val on: Boolean,
    val available: Boolean,
    val updatedAtEpochMs: Long,
    val command: String,
    val source: String
)

data class SensorSnapshot(
    val temperatureC: Double?,
    val humidityPct: Double?,
    val dhtAvailable: Boolean?,
    val microphone: String,
    val inmp441: String,
    val updatedLabel: String
)

data class SystemInfo(
    val controller: String,
    val network: String,
    val address: String,
    val mockMode: Boolean?,
    val detail: String
)

data class AppSettings(
    val remoteEnabled: Boolean = false,
    val baseUrl: String = "",
    val healthPath: String = "/health",
    val devicesPath: String = "/devices",
    val deviceCommandPath: String = "/devices/{id}",
    val scenesPath: String = "/scenes",
    val sensorsPath: String = "/sensors",
    val systemPath: String = "/system"
)

data class CommandResult(val success: Boolean, val message: String)

object DeviceCatalog {
    fun initial(now: Long = System.currentTimeMillis()): List<SmartDevice> = listOf(
        device("light_1", "Light 1", now),
        device("light_2", "Light 2", now),
        device("led_tube", "LED Tube", now),
        device("led_bulb", "LED Bulb", now),
        device("fan", "Fan", now),
        device("tv_power", "TV Power", now),
        device("water_pump", "Water Pump", now)
    )

    private fun device(id: String, name: String, now: Long) = SmartDevice(
        id = id,
        name = name,
        on = false,
        available = true,
        updatedAtEpochMs = now,
        command = "idle",
        source = "software simulation"
    )
}

private val clock: DateTimeFormatter =
    DateTimeFormatter.ofPattern("dd MMM, HH:mm:ss").withZone(ZoneId.systemDefault())

fun formatTime(epochMs: Long): String = clock.format(Instant.ofEpochMilli(epochMs))
