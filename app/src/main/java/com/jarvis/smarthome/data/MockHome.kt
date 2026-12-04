package com.jarvis.smarthome.data

import com.jarvis.smarthome.model.CommandResult
import com.jarvis.smarthome.model.DeviceCatalog
import com.jarvis.smarthome.model.SceneId
import com.jarvis.smarthome.model.SensorSnapshot
import com.jarvis.smarthome.model.SmartDevice
import com.jarvis.smarthome.model.SystemInfo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MockHome {
    private val mutex = Mutex()
    private var devices: List<SmartDevice> = DeviceCatalog.initial()

    suspend fun devices(): List<SmartDevice> = mutex.withLock { devices.map { it.copy() } }

    fun sensors(): SensorSnapshot = SensorSnapshot(
        temperatureC = null,
        humidityPct = null,
        dhtAvailable = false,
        microphone = "Not connected",
        inmp441 = "Not connected",
        updatedLabel = "No live reading in software simulation"
    )

    fun system(): SystemInfo = SystemInfo(
        controller = "Phone simulation",
        network = "No controller selected",
        address = "—",
        mockMode = true,
        detail = "Outputs stay in software. This phone does not drive relays."
    )

    suspend fun toggle(id: String): CommandResult = mutex.withLock {
        val current = devices.find { it.id == id }
            ?: return CommandResult(false, "Unknown device $id")
        if (!current.available) {
            return CommandResult(false, "${current.name} is unavailable")
        }
        val now = System.currentTimeMillis()
        devices = devices.map { device ->
            if (device.id == id) {
                device.copy(
                    on = !device.on,
                    updatedAtEpochMs = now,
                    command = "simulated",
                    source = "software simulation"
                )
            } else {
                device
            }
        }
        val updated = devices.first { it.id == id }
        CommandResult(true, "${updated.name} simulated ${if (updated.on) "on" else "off"}")
    }

    suspend fun applyScene(scene: SceneId): CommandResult = mutex.withLock {
        devices = SceneEngine.apply(scene, devices, System.currentTimeMillis())
        CommandResult(true, "${scene.wire} applied in software simulation")
    }
}
