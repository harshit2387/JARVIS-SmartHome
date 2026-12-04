package com.jarvis.smarthome.data

import android.content.Context
import com.jarvis.smarthome.model.AppSettings

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_settings", Context.MODE_PRIVATE)

    fun load(): AppSettings = AppSettings(
        remoteEnabled = prefs.getBoolean(KEY_REMOTE, false),
        baseUrl = prefs.getString(KEY_BASE, "") ?: "",
        healthPath = prefs.getString(KEY_HEALTH, "/health") ?: "/health",
        devicesPath = prefs.getString(KEY_DEVICES, "/devices") ?: "/devices",
        deviceCommandPath = prefs.getString(KEY_COMMAND, "/devices/{id}") ?: "/devices/{id}",
        scenesPath = prefs.getString(KEY_SCENES, "/scenes") ?: "/scenes",
        sensorsPath = prefs.getString(KEY_SENSORS, "/sensors") ?: "/sensors",
        systemPath = prefs.getString(KEY_SYSTEM, "/system") ?: "/system"
    )

    fun save(settings: AppSettings) {
        prefs.edit()
            .putBoolean(KEY_REMOTE, settings.remoteEnabled)
            .putString(KEY_BASE, settings.baseUrl.trim())
            .putString(KEY_HEALTH, settings.healthPath.trim().ifBlank { "/health" })
            .putString(KEY_DEVICES, settings.devicesPath.trim().ifBlank { "/devices" })
            .putString(KEY_COMMAND, settings.deviceCommandPath.trim().ifBlank { "/devices/{id}" })
            .putString(KEY_SCENES, settings.scenesPath.trim().ifBlank { "/scenes" })
            .putString(KEY_SENSORS, settings.sensorsPath.trim().ifBlank { "/sensors" })
            .putString(KEY_SYSTEM, settings.systemPath.trim().ifBlank { "/system" })
            .apply()
    }

    companion object {
        private const val KEY_REMOTE = "remote"
        private const val KEY_BASE = "base"
        private const val KEY_HEALTH = "health"
        private const val KEY_DEVICES = "devices"
        private const val KEY_COMMAND = "command"
        private const val KEY_SCENES = "scenes"
        private const val KEY_SENSORS = "sensors"
        private const val KEY_SYSTEM = "system"
    }
}
