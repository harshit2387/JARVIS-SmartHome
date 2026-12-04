package com.jarvis.smarthome.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.smarthome.JarvisUiState
import com.jarvis.smarthome.model.AppSettings
import com.jarvis.smarthome.model.SceneId
import com.jarvis.smarthome.model.SmartDevice
import com.jarvis.smarthome.model.formatTime

@Composable
fun HomePage(state: JarvisUiState, onScene: (SceneId) -> Unit) {
    val onCount = state.devices.count { it.on }
    Page {
        Panel {
            Text("Control surface", color = Muted, fontSize = 12.sp, letterSpacing = 1.sp)
            Text("$onCount of ${state.devices.size} devices on", color = Cream, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            Text(
                "Same seven logical devices as the TFT and the controller. States here are software until a verified link confirms them.",
                color = Muted,
                fontSize = 13.sp
            )
        }
        Text("Scenes", color = Gold, fontSize = 13.sp, letterSpacing = 1.sp)
        SceneId.entries.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { scene ->
                    Button(
                        onClick = { onScene(scene) },
                        enabled = !state.busyScene && state.busyDeviceId == null,
                        modifier = Modifier.weight(1f).height(52.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Card, contentColor = GoldSoft)
                    ) {
                        Text(scene.title)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun DevicesPage(state: JarvisUiState, onToggle: (SmartDevice) -> Unit) {
    Page {
        state.devices.forEach { device ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    DeviceGlyph(device.id, device.on)
                    Column(Modifier.weight(1f)) {
                        Text(device.name, color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                        Text(device.id, color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = device.on,
                        onCheckedChange = { if (device.available) onToggle(device) },
                        enabled = device.available && state.busyDeviceId == null && !state.busyScene,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Navy,
                            checkedTrackColor = Gold,
                            uncheckedThumbColor = Cream,
                            uncheckedTrackColor = CardEdge
                        )
                    )
                }
                Text(
                    if (device.on) "On" else "Off",
                    color = if (device.on) Live else Muted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "${if (device.available) "Available" else "Unavailable"} · ${device.command}",
                    color = Muted,
                    fontSize = 12.sp
                )
                Text(formatTime(device.updatedAtEpochMs), color = Muted, fontSize = 12.sp)
                if (state.busyDeviceId == device.id) {
                    Text("Waiting for confirmation", color = Gold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun ScenesPage(state: JarvisUiState, onScene: (SceneId) -> Unit) {
    Page {
        SceneId.entries.forEach { scene ->
            Panel {
                Text(scene.title, color = GoldSoft, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Text(scene.wire, color = Gold, fontSize = 11.sp, letterSpacing = 1.sp)
                Text(scene.detail, color = Cream, fontSize = 14.sp)
                Button(
                    onClick = { onScene(scene) },
                    enabled = !state.busyScene && state.busyDeviceId == null,
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                ) {
                    Text(if (state.busyScene) "Working" else "Apply")
                }
            }
        }
    }
}

@Composable
fun SensorsPage(state: JarvisUiState) {
    val sensors = state.sensors
    Page {
        Panel {
            Text("DHT22", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text(
                sensors.temperatureC?.let { "${"%.1f".format(it)} °C" } ?: "No temperature",
                color = Cream,
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                sensors.humidityPct?.let { "${"%.0f".format(it)} % humidity" } ?: "No humidity",
                color = Cream,
                fontSize = 16.sp
            )
            Text(
                when (sensors.dhtAvailable) {
                    true -> "Sensor available"
                    false -> "Sensor not available"
                    null -> "Availability not reported"
                },
                color = Muted,
                fontSize = 13.sp
            )
            Text(sensors.updatedLabel, color = Muted, fontSize = 12.sp)
        }
        Panel {
            Text("Microphone", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text(sensors.microphone, color = Cream, fontSize = 16.sp)
            Text("INMP441", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
            Text(sensors.inmp441, color = Cream, fontSize = 16.sp)
            Text(
                "Sound is reported as status only. This screen does not record or upload audio.",
                color = Muted,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
fun SystemPage(state: JarvisUiState, onDraft: (AppSettings) -> Unit, onConnect: (AppSettings) -> Unit, onSimulate: () -> Unit) {
    var pathsOpen by rememberSaveable { mutableStateOf(false) }
    val settings = state.settings
    Page {
        Panel {
            Text("Where this phone sits", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text("TFT ESP32-S3 and this phone both read the relay controller.", color = Cream, fontSize = 14.sp)
            Text(state.system.detail.ifBlank { "Waiting for a status read." }, color = Muted, fontSize = 13.sp)
            Text("Controller: ${state.system.controller}", color = Cream, fontSize = 13.sp)
            Text("Network: ${state.system.network}", color = Cream, fontSize = 13.sp)
            Text("Address: ${state.system.address}", color = Cream, fontSize = 13.sp)
            Text(
                when (state.system.mockMode) {
                    true -> "Controller mock mode: software only"
                    false -> "Relay outputs are armed. This phone sends commands only. Mains on the relay contacts must be installed by a qualified person."
                    null -> "Mock mode was not in the last system payload."
                },
                color = if (state.system.mockMode == false) Danger else Muted,
                fontSize = 13.sp
            )
        }
        Panel {
            Text("Link", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text(
                "Commands use HTTP JSON, the same style as the FastAPI backend. The phone polls every 3 seconds after a health check succeeds. A failed command never marks a device as changed.",
                color = Cream,
                fontSize = 13.sp
            )
            Field("Backend or controller URL", settings.baseUrl) { onDraft(settings.copy(baseUrl = it)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onConnect(settings) },
                    colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
                ) { Text("Test and connect") }
                Button(
                    onClick = onSimulate,
                    colors = ButtonDefaults.buttonColors(containerColor = CardEdge, contentColor = Cream)
                ) { Text("Simulate") }
            }
            Button(
                onClick = { onConnect(settings.copy(baseUrl = "http://jarvis-controller.local")) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Navy)
            ) { Text("Sync with relay controller") }
            Text(
                "The controller answers at http://jarvis-controller.local when it is on the same Wi-Fi. You can also type the IP address printed on the TFT System page.",
                color = Muted,
                fontSize = 12.sp
            )
            Button(
                onClick = { pathsOpen = !pathsOpen },
                colors = ButtonDefaults.buttonColors(containerColor = CardEdge, contentColor = GoldSoft)
            ) { Text(if (pathsOpen) "Hide paths" else "Show paths") }
            if (pathsOpen) {
                Field("Health", settings.healthPath) { onDraft(settings.copy(healthPath = it)) }
                Field("Devices", settings.devicesPath) { onDraft(settings.copy(devicesPath = it)) }
                Field("Command", settings.deviceCommandPath) { onDraft(settings.copy(deviceCommandPath = it)) }
                Field("Scenes", settings.scenesPath) { onDraft(settings.copy(scenesPath = it)) }
                Field("Sensors", settings.sensorsPath) { onDraft(settings.copy(sensorsPath = it)) }
                Field("System", settings.systemPath) { onDraft(settings.copy(systemPath = it)) }
                Text("Command path must contain {id}.", color = Muted, fontSize = 12.sp)
            }
        }
        Panel {
            Text("Protocol", color = Gold, fontSize = 12.sp, letterSpacing = 1.sp)
            Text(
                "Use HTTP JSON between this phone, the dashboard, and the Python service while the controller already speaks HTTP. Add MQTT on the Kali machine when more than these two ESP32 boards publish state: QoS 1, retained state topics, commands on a separate set topic. Keep Bluetooth as a same-room fallback, not the main link.",
                color = Cream,
                fontSize = 13.sp
            )
        }
    }
}

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = { content() }
    )
}

@Composable
private fun Field(label: String, value: String, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onValue,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = Gold,
            unfocusedBorderColor = CardEdge,
            focusedTextColor = Cream,
            unfocusedTextColor = Cream,
            cursorColor = Gold,
            focusedLabelColor = Gold,
            unfocusedLabelColor = Muted,
            focusedContainerColor = Navy,
            unfocusedContainerColor = Navy
        )
    )
}
