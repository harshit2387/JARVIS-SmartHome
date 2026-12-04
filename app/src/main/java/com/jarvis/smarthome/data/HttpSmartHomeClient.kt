package com.jarvis.smarthome.data

import com.jarvis.smarthome.model.AppSettings
import com.jarvis.smarthome.model.CommandResult
import com.jarvis.smarthome.model.SceneId
import com.jarvis.smarthome.model.SensorSnapshot
import com.jarvis.smarthome.model.SmartDevice
import com.jarvis.smarthome.model.SystemInfo
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class HttpSmartHomeClient {
    private val json = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .callTimeout(8, TimeUnit.SECONDS)
        .build()

    fun health(settings: AppSettings): CommandResult {
        val url = join(settings.baseUrl, settings.healthPath)
        val response = execute(Request.Builder().url(url).get().build())
        return if (response.code in 200..299) {
            CommandResult(true, "Health ${response.code} from $url")
        } else {
            CommandResult(false, "Health ${response.code} from $url. ${response.body.take(180)}")
        }
    }

    fun devices(settings: AppSettings): List<SmartDevice> {
        val url = join(settings.baseUrl, settings.devicesPath)
        val response = execute(Request.Builder().url(url).get().build())
        if (response.code !in 200..299) {
            throw IllegalStateException("Devices ${response.code}. ${response.body.take(180)}")
        }
        return parseDevices(response.body)
    }

    fun setDevice(settings: AppSettings, id: String, on: Boolean): CommandResult {
        val path = settings.deviceCommandPath.replace("{id}", id)
        val url = join(settings.baseUrl, path)
        val payload = JSONObject()
            .put("id", id)
            .put("on", on)
            .put("source", "android")
            .toString()
        val response = execute(
            Request.Builder()
                .url(url)
                .post(payload.toRequestBody(json))
                .build()
        )
        return if (response.code in 200..299) {
            CommandResult(true, "Controller accepted $id")
        } else {
            CommandResult(false, "Command ${response.code} for $id. ${response.body.take(180)}")
        }
    }

    fun applyScene(settings: AppSettings, scene: SceneId): CommandResult {
        val url = join(settings.baseUrl, settings.scenesPath)
        val payload = JSONObject()
            .put("scene", scene.wire)
            .put("source", "android")
            .toString()
        val response = execute(
            Request.Builder()
                .url(url)
                .post(payload.toRequestBody(json))
                .build()
        )
        return if (response.code in 200..299) {
            CommandResult(true, "${scene.wire} accepted")
        } else {
            CommandResult(false, "Scene ${response.code}. ${response.body.take(180)}")
        }
    }

    fun sensors(settings: AppSettings): SensorSnapshot {
        val url = join(settings.baseUrl, settings.sensorsPath)
        val response = execute(Request.Builder().url(url).get().build())
        if (response.code !in 200..299) {
            throw IllegalStateException("Sensors ${response.code}. ${response.body.take(160)}")
        }
        return parseSensors(response.body)
    }

    fun system(settings: AppSettings): SystemInfo {
        val url = join(settings.baseUrl, settings.systemPath)
        val response = execute(Request.Builder().url(url).get().build())
        if (response.code !in 200..299) {
            throw IllegalStateException("System ${response.code}. ${response.body.take(160)}")
        }
        return parseSystem(response.body, settings.baseUrl)
    }

    private fun execute(request: Request): HttpText {
        client.newCall(request).execute().use { response ->
            return HttpText(response.code, response.body?.string().orEmpty())
        }
    }

    companion object {
        fun join(baseUrl: String, path: String): String {
            val base = baseUrl.trim().trimEnd('/')
            val suffix = if (path.trim().startsWith("/")) path.trim() else "/${path.trim()}"
            return base + suffix
        }

        fun parseDevices(body: String): List<SmartDevice> {
            val array = deviceArray(body)
            if (array.length() == 0) {
                throw JSONException("Device list is empty")
            }
            val now = System.currentTimeMillis()
            return List(array.length()) { index ->
                val item = array.getJSONObject(index)
                val id = firstString(item, "id", "device_id", "deviceId")
                    ?: throw JSONException("Device at $index has no id")
                if (!item.has("on") && !item.has("state") && !item.has("power")) {
                    throw JSONException("$id has no state field")
                }
                SmartDevice(
                    id = id,
                    name = firstString(item, "name", "display_name", "label") ?: id,
                    on = readOn(item),
                    available = if (item.has("available")) item.optBoolean("available", true) else true,
                    updatedAtEpochMs = readEpoch(item) ?: now,
                    command = firstString(item, "command", "command_status") ?: "reported",
                    source = "controller"
                )
            }
        }

        private fun deviceArray(body: String): JSONArray {
            val trimmed = body.trim()
            if (trimmed.startsWith("[")) return JSONArray(trimmed)
            val obj = JSONObject(trimmed)
            return when {
                obj.opt("devices") is JSONArray -> obj.getJSONArray("devices")
                obj.opt("data") is JSONArray -> obj.getJSONArray("data")
                else -> throw JSONException("Response has no device list")
            }
        }

        private fun readOn(item: JSONObject): Boolean {
            if (item.has("on")) return item.optBoolean("on", false)
            val raw = firstString(item, "state", "power")?.lowercase()
            return raw == "on" || raw == "1" || raw == "true"
        }

        private fun readEpoch(item: JSONObject): Long? {
            if (item.has("updated_at_ms")) return item.optLong("updated_at_ms")
            if (item.has("updatedAtEpochMs")) return item.optLong("updatedAtEpochMs")
            return null
        }

        private fun firstString(item: JSONObject, vararg keys: String): String? {
            keys.forEach { key ->
                if (item.has(key) && !item.isNull(key)) {
                    val value = item.optString(key)
                    if (value.isNotBlank()) return value
                }
            }
            return null
        }

        fun parseSensors(body: String): SensorSnapshot {
            val obj = unwrap(body)
            return SensorSnapshot(
                temperatureC = obj.optDoubleOrNull("temperature", "temperature_c", "temp_c"),
                humidityPct = obj.optDoubleOrNull("humidity", "humidity_pct"),
                dhtAvailable = if (obj.has("dht_available") || obj.has("dhtAvailable")) {
                    obj.optBoolean("dht_available", obj.optBoolean("dhtAvailable", false))
                } else {
                    null
                },
                microphone = firstString(obj, "microphone", "mic") ?: "Not reported",
                inmp441 = firstString(obj, "inmp441", "i2s") ?: "Not reported",
                updatedLabel = firstString(obj, "updated", "updated_label") ?: "Reported by controller"
            )
        }

        fun parseSystem(body: String, baseUrl: String): SystemInfo {
            val obj = unwrap(body)
            return SystemInfo(
                controller = firstString(obj, "controller", "board", "name") ?: "Controller",
                network = firstString(obj, "network", "wifi", "ssid") ?: "Reported",
                address = firstString(obj, "address", "ip") ?: baseUrl,
                mockMode = if (obj.has("mock") || obj.has("mock_mode") || obj.has("software_mock")) {
                    obj.optBoolean("mock", obj.optBoolean("mock_mode", obj.optBoolean("software_mock", true)))
                } else {
                    null
                },
                detail = firstString(obj, "detail", "message", "mode") ?: "State reported by controller"
            )
        }

        private fun unwrap(body: String): JSONObject {
            val obj = JSONObject(body.trim())
            val data = obj.opt("data")
            return if (data is JSONObject) data else obj
        }

        private fun JSONObject.optDoubleOrNull(vararg keys: String): Double? {
            keys.forEach { key ->
                if (has(key) && !isNull(key)) {
                    val value = optDouble(key, Double.NaN)
                    if (!value.isNaN()) return value
                }
            }
            return null
        }
    }
}

private data class HttpText(val code: Int, val body: String)
