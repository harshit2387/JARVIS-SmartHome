package com.jarvis.smarthome

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jarvis.smarthome.data.HttpSmartHomeClient
import com.jarvis.smarthome.data.MockHome
import com.jarvis.smarthome.data.SettingsStore
import com.jarvis.smarthome.model.AppSettings
import com.jarvis.smarthome.model.DeviceCatalog
import com.jarvis.smarthome.model.LinkStatus
import com.jarvis.smarthome.model.SceneId
import com.jarvis.smarthome.model.SensorSnapshot
import com.jarvis.smarthome.model.SmartDevice
import com.jarvis.smarthome.model.SystemInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class JarvisUiState(
    val settings: AppSettings = AppSettings(),
    val devices: List<SmartDevice> = emptyList(),
    val sensors: SensorSnapshot = SensorSnapshot(null, null, false, "Not connected", "Not connected", "—"),
    val system: SystemInfo = SystemInfo("—", "—", "—", true, ""),
    val link: LinkStatus = LinkStatus.SIMULATION,
    val banner: String? = null,
    val busyDeviceId: String? = null,
    val busyScene: Boolean = false
)

class JarvisViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SettingsStore(app)
    private val mock = MockHome()
    private val http = HttpSmartHomeClient()
    private val _ui = MutableStateFlow(JarvisUiState())
    val ui: StateFlow<JarvisUiState> = _ui
    private var pollJob: Job? = null

    init {
        val settings = store.load().copy(remoteEnabled = false)
        store.save(settings)
        _ui.value = JarvisUiState(
            settings = settings,
            devices = DeviceCatalog.initial(),
            sensors = mock.sensors(),
            system = mock.system(),
            link = LinkStatus.SIMULATION,
            banner = "Software simulation. No mains output is connected from this phone."
        )
    }

    fun updateDraft(settings: AppSettings) {
        val draft = settings.copy(remoteEnabled = _ui.value.settings.remoteEnabled)
        store.save(draft)
        _ui.update { it.copy(settings = draft) }
    }

    fun useSimulation() {
        pollJob?.cancel()
        val settings = _ui.value.settings.copy(remoteEnabled = false)
        store.save(settings)
        viewModelScope.launch {
            _ui.update {
                it.copy(
                    settings = settings,
                    devices = mock.devices(),
                    sensors = mock.sensors(),
                    system = mock.system(),
                    link = LinkStatus.SIMULATION,
                    banner = "Software simulation. Commands stay on this phone.",
                    busyDeviceId = null,
                    busyScene = false
                )
            }
        }
    }

    fun connect(settings: AppSettings) {
        val clean = settings.copy(baseUrl = settings.baseUrl.trim(), remoteEnabled = false)
        if (!clean.baseUrl.startsWith("http://") && !clean.baseUrl.startsWith("https://")) {
            _ui.update { it.copy(banner = "Enter a verified address, including http:// or https://. No address is assumed.") }
            return
        }
        store.save(clean)
        _ui.update { it.copy(settings = clean, link = LinkStatus.CHECKING, banner = "Checking controller health…") }
        viewModelScope.launch {
            val health = withContext(Dispatchers.IO) {
                runCatching { http.health(clean) }.getOrElse { error ->
                    com.jarvis.smarthome.model.CommandResult(false, error.message ?: "Connection failed")
                }
            }
            if (!health.success) {
                _ui.update {
                    it.copy(
                        link = LinkStatus.OFFLINE,
                        banner = health.message + " Device states were not changed."
                    )
                }
                return@launch
            }
            val online = clean.copy(remoteEnabled = true)
            store.save(online)
            _ui.update { it.copy(settings = online, banner = health.message) }
            refresh(online, announce = true)
            startPolling()
        }
    }

    fun toggle(device: SmartDevice) {
        if (_ui.value.busyDeviceId != null || _ui.value.busyScene) return
        val settings = _ui.value.settings
        if (!settings.remoteEnabled) {
            viewModelScope.launch {
                val result = mock.toggle(device.id)
                _ui.update {
                    it.copy(
                        devices = mock.devices(),
                        banner = result.message,
                        link = LinkStatus.SIMULATION
                    )
                }
            }
            return
        }
        _ui.update { it.copy(busyDeviceId = device.id, banner = "Sending ${device.name}…") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { http.setDevice(settings, device.id, !device.on) }.getOrElse { error ->
                    com.jarvis.smarthome.model.CommandResult(false, error.message ?: "Command failed")
                }
            }
            if (!result.success) {
                _ui.update {
                    it.copy(
                        busyDeviceId = null,
                        link = LinkStatus.OFFLINE,
                        banner = result.message + " The previous state was kept."
                    )
                }
                return@launch
            }
            refresh(settings, announce = false)
            _ui.update { state ->
                state.copy(
                    busyDeviceId = null,
                    banner = if (state.link == LinkStatus.ONLINE) {
                        "${device.name} confirmed by a fresh status read."
                    } else {
                        "Command returned success, but the status read failed. The cards show the last confirmed list."
                    }
                )
            }
        }
    }

    fun applyScene(scene: SceneId) {
        if (_ui.value.busyDeviceId != null || _ui.value.busyScene) return
        val settings = _ui.value.settings
        if (!settings.remoteEnabled) {
            viewModelScope.launch {
                val result = mock.applyScene(scene)
                _ui.update {
                    it.copy(
                        devices = mock.devices(),
                        banner = result.message,
                        link = LinkStatus.SIMULATION
                    )
                }
            }
            return
        }
        _ui.update { it.copy(busyScene = true, banner = "Sending ${scene.wire}…") }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { http.applyScene(settings, scene) }.getOrElse { error ->
                    com.jarvis.smarthome.model.CommandResult(false, error.message ?: "Scene failed")
                }
            }
            if (!result.success) {
                _ui.update {
                    it.copy(
                        busyScene = false,
                        link = LinkStatus.OFFLINE,
                        banner = result.message + " Device states were not changed."
                    )
                }
                return@launch
            }
            refresh(settings, announce = false)
            _ui.update { state ->
                state.copy(busyScene = false, banner = "${scene.wire}: ${result.message}")
            }
        }
    }

    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            while (isActive) {
                delay(3000)
                val settings = _ui.value.settings
                if (!settings.remoteEnabled) break
                if (_ui.value.busyDeviceId == null && !_ui.value.busyScene) {
                    refresh(settings, announce = false)
                }
            }
        }
    }

    private suspend fun refresh(settings: AppSettings, announce: Boolean) {
        val deviceResult = withContext(Dispatchers.IO) { runCatching { http.devices(settings) } }
        val devices = deviceResult.getOrNull()
        if (devices == null) {
            _ui.update {
                it.copy(
                    link = LinkStatus.OFFLINE,
                    banner = deviceResult.exceptionOrNull()?.message
                        ?: "Status read failed. Showing the last confirmed devices."
                )
            }
            return
        }
        val sensors = withContext(Dispatchers.IO) { runCatching { http.sensors(settings) }.getOrNull() }
        val system = withContext(Dispatchers.IO) { runCatching { http.system(settings) }.getOrNull() }
        _ui.update { state ->
            state.copy(
                devices = devices,
                sensors = sensors ?: state.sensors,
                system = system ?: state.system.copy(address = settings.baseUrl),
                link = LinkStatus.ONLINE,
                banner = if (announce) "Controller is online. States below are the last confirmed read." else state.banner
            )
        }
    }
}
