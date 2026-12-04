package com.jarvis.smarthome

import com.jarvis.smarthome.data.SceneEngine
import com.jarvis.smarthome.model.DeviceCatalog
import com.jarvis.smarthome.model.SceneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneEngineTest {
    @Test
    fun nightTurnsEveryDeviceOff() {
        val result = SceneEngine.apply(SceneId.NIGHT, DeviceCatalog.initial(), now = 10L)
        assertTrue(result.all { !it.on })
        assertTrue(result.none { it.id == "water_pump" && it.on })
    }

    @Test
    fun theatreKeepsRoomLightsOffAndTvOn() {
        val result = SceneEngine.apply(SceneId.THEATRE, DeviceCatalog.initial(), now = 10L)
        val on = result.filter { it.on }.map { it.id }.toSet()
        assertEquals(setOf("led_bulb", "tv_power"), on)
    }

    @Test
    fun studyAndWelcomeLeavePumpAndFanOff() {
        listOf(SceneId.STUDY, SceneId.WELCOME).forEach { scene ->
            val on = SceneEngine.devicesOn(scene)
            assertFalse("fan" in on)
            assertFalse("water_pump" in on)
            assertFalse("tv_power" in on)
        }
    }
}
