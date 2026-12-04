package com.jarvis.smarthome.data

import com.jarvis.smarthome.model.SceneId
import com.jarvis.smarthome.model.SmartDevice

object SceneEngine {
    fun devicesOn(scene: SceneId): Set<String> = when (scene) {
        SceneId.STUDY -> setOf("light_1", "led_tube", "led_bulb")
        SceneId.THEATRE -> setOf("led_bulb", "tv_power")
        SceneId.NIGHT -> emptySet()
        SceneId.WELCOME -> setOf("light_1", "light_2", "led_tube", "led_bulb")
    }

    fun apply(scene: SceneId, devices: List<SmartDevice>, now: Long): List<SmartDevice> {
        val onIds = devicesOn(scene)
        return devices.map { device ->
            device.copy(
                on = device.id in onIds,
                updatedAtEpochMs = now,
                command = "scene ${scene.wire}",
                source = "software simulation"
            )
        }
    }
}
