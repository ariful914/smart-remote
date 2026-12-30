package com.example.smartremote.ui

import android.app.Application
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Handler
import android.os.Looper
import com.example.smartremote.RemoteService
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.smartremote.discovery.TvDiscovery
import com.example.smartremote.model.TvDevice
import com.example.smartremote.remote.AndroidTvRemoteTransport
import com.example.smartremote.remote.RemoteCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

data class PickerState(
    val devices: List<TvDevice> = emptyList(),
    val isScanning: Boolean = false,
    val status: String = ""
)

data class RemoteUiState(
    val selectedDevice: TvDevice? = null,
    val retrying: Boolean = false,
    val status: String = "Find a TV on Wi-Fi",
    val prompt: Boolean = false,
    val ready: Boolean = false,
    val error: String? = null
)

class RemoteViewModel(private val app: Application) : AndroidViewModel(app) {
    private val discovery = TvDiscovery(app)
    private val _state = MutableStateFlow(RemoteUiState())
    val state = _state.asStateFlow()
    private val _picker = MutableStateFlow(PickerState())
    val picker = _picker.asStateFlow()
    private var transport: AndroidTvRemoteTransport? = null
    private var session: Job? = null
    private var generation = 0
    private var keys: Channel<RemoteCommand>? = null

    private val prefs = app.getSharedPreferences("lastRemote", Application.MODE_PRIVATE)
    private var lastDevice = if (prefs.getString("type", null) == "BT") {
        // Older versions stored a Bluetooth address in the host field.
        prefs.edit().clear().apply()
        null
    } else prefs.getString("host", null)?.let { host ->
        TvDevice(prefs.getString("name", null) ?: host, host,
            prefs.getInt("port", 0).takeIf { it > 0 })
    }
    private var remembered = lastDevice.takeIf { prefs.getBoolean("autoConnect", true) }
    private var visible = false
    private var retry: Job? = null
    private var failures = 0
    private var scanJob: Job? = null
    private var scanId = 0

    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wifiNetworks = linkedSetOf<Network>()
    private var monitor: ConnectivityManager.NetworkCallback? = null
    private val service = Intent(app, RemoteService::class.java)

    private val history = app.getSharedPreferences("savedTVs", Application.MODE_PRIVATE)
    private val _saved = MutableStateFlow(
        (listOfNotNull(lastDevice) + history.all.keys.filter { it.startsWith("name:") }.map {
            val host = it.removePrefix("name:")
            TvDevice(history.getString(it, null) ?: host, host, history.getInt("port:$host", 6466))
        }).distinctBy { it.host }
    )
    val saved = _saved.asStateFlow()

    init {
        // Migrate the last TV from versions that predate the saved device list.
        lastDevice?.let { if (!history.contains("name:${it.host}")) saveDevice(it) }
    }

    private fun saveDevice(device: TvDevice) {
        history.edit().putString("name:${device.host}", device.name)
            .putInt("port:${device.host}", device.port ?: 6466).apply()
    }

    fun forget(device: TvDevice) {
        val host = device.host
        if (state.value.selectedDevice?.host == host) disconnect()
        if (lastDevice?.host == host) {
            lastDevice = null
            prefs.edit().clear().apply()
        }
        history.edit().remove("name:$host").remove("port:$host").apply()
        app.getSharedPreferences("tvKeysV2", Application.MODE_PRIVATE).edit()
            .remove(host).remove("v3:$host").apply()
        _saved.value = _saved.value.filterNot { it.host == host }
    }

    fun clearError() {
        _state.value = state.value.copy(error = null)
    }

    fun onVisible() {
        visible = true
        if (remembered != null) keepConnected()
    }

    fun onHidden() {
        visible = false
    }

    private fun keepConnected() {
        if (visible) {
            try {
                app.startForegroundService(service)
            } catch (e: IllegalStateException) {
                android.util.Log.w("SmartRemote", "Background connection unavailable", e)
            }
        }
        resumePairedSession()
    }

    // Also called when Android restarts the foreground service after process death.
    fun resumePairedSession(): Boolean {
        if (remembered == null) return false
        if (monitor == null) {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    if (monitor !== this) return
                    wifiNetworks.add(network)
                    retryNow()
                }

                override fun onLost(network: Network) {
                    if (monitor !== this) return
                    wifiNetworks.remove(network)
                    val active = state.value.selectedDevice?.network
                    if (active == network || (active == null && wifiNetworks.isEmpty())) {
                        stopSession()
                        retryNow()
                    }
                }
            }
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            monitor = callback
            connectivity.registerNetworkCallback(request, callback, Handler(Looper.getMainLooper()))
        }
        if (transport == null && retry?.isActive != true) retryNow()
        return true
    }

    fun retryNow() {
        val device = remembered ?: return
        if (transport != null) return
        val wifi = wifiNetworks.firstOrNull()
        if (wifi == null) {
            _state.value = state.value.copy(selectedDevice = device, ready = false,
                retrying = true, status = "Waiting for Wi-Fi…")
            return
        }
        connect(device.copy(network = wifi), reset = false, restoring = true)
    }

    private fun connected(device: TvDevice) {
        val host = device.host
        remembered = device.copy(network = null)
        lastDevice = remembered
        saveDevice(device)
        _saved.value = listOf(device.copy(network = null)) + _saved.value.filterNot { it.host == host }
        failures = 0
        prefs.edit().putString("host", host).putString("name", device.name)
            .putInt("port", device.port ?: 0).putBoolean("autoConnect", true).remove("type").apply()
        _state.value = state.value.copy(selectedDevice = device, ready = true,
            retrying = false, status = "Wi-Fi connected")
        keepConnected()
    }

    private fun lost(reason: String) {
        val device = remembered ?: return disconnect(reason)
        stopSession()
        if (wifiNetworks.isEmpty()) return retryNow()
        val seconds = minOf(30, 1 shl failures.coerceAtMost(5))
        failures = minOf(5, failures + 1)
        _state.value = state.value.copy(selectedDevice = device, ready = false, retrying = true,
            status = "Wi-Fi · Retrying in ${seconds}s · ${reason.take(90)}")
        retry = viewModelScope.launch {
            delay(seconds * 1000L)
            retryNow()
        }
    }

    // Each connection owns its queue. Rapid presses stay ordered on IO and
    // cannot be delivered to a different TV after switching devices.
    private fun startWriter(remote: AndroidTvRemoteTransport, id: Int) {
        val queue = Channel<RemoteCommand>(16)
        keys = queue
        viewModelScope.launch(Dispatchers.IO) {
            try {
                for (key in queue) remote.send(key)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main.immediate) {
                    if (id == generation) lost("Could not send key")
                }
            }
        }
    }

    private fun stopSession() {
        generation++
        keys?.cancel()
        keys = null
        retry?.cancel()
        retry = null
        session?.cancel()
        transport?.close()
        transport = null
    }

    private fun stopScan() {
        scanId++
        scanJob?.cancel()
        discovery.stop()
    }

    private fun stopMonitoring() {
        monitor?.let { connectivity.unregisterNetworkCallback(it) }
        monitor = null
        wifiNetworks.clear()
        app.stopService(service)
    }

    fun disconnect(message: String = "Disconnected") {
        stopMonitoring()
        stopSession()
        dismissPicker()
        // Disconnect stops automatic retries but keeps the last working address in Find TV.
        prefs.edit().putBoolean("autoConnect", false).apply()
        remembered = null
        failures = 0
        _state.value = RemoteUiState(status = message)
    }

    fun dismissPicker() {
        stopScan()
        _picker.value = PickerState()
    }



    fun scan() {
        stopScan()
        val id = scanId
        _picker.value = PickerState(isScanning = true, status = "Searching for Android TVs…")
        try {
            // TvDiscovery delivers callbacks on the main thread.
            discovery.start({ device ->
                val current = _picker.value
                if (id == scanId && current.devices.none { it.host == device.host }) {
                    _picker.value = current.copy(devices = current.devices + device)
                }
            }, { message ->
                if (id == scanId) _picker.value = _picker.value.copy(status = message)
            })
        } catch (e: RuntimeException) {
            _picker.value = PickerState(status = "Discovery unavailable. Enter the TV IP.")
            return
        }
        scanJob = viewModelScope.launch {
            delay(12000)
            stopScan()
            val current = _picker.value
            _picker.value = current.copy(isScanning = false, status =
                if (current.devices.isEmpty()) "No TVs found. Check Wi-Fi or enter IP."
                else "Select your TV")
        }
    }

    fun select(device: TvDevice, reset: Boolean = false) {
        if (!reset && device.host == remembered?.host) {
            if (!state.value.ready) connect(device, reset = false, restoring = true)
            return
        }
        disconnect()
        connect(device, reset, restoring = false)
    }

    private fun connect(device: TvDevice, reset: Boolean, restoring: Boolean) {
        val host = device.host
        stopSession()
        val id = generation
        _state.value = state.value.copy(selectedDevice = device, ready = false, retrying = false,
            status = if (restoring) "Reconnecting…" else "Connecting…")
        fun ready() {
            if (id != generation || state.value.ready) return
            startWriter(transport ?: return, id)
            connected(device)
        }
        fun fail(reason: String) {
            if (id == generation) lost(reason)
        }
        session = viewModelScope.launch {
            try {
                val remote = AndroidTvRemoteTransport(app, device.network)
                transport = remote
                withContext(Dispatchers.IO) {
                    remote.connect(host, device.port ?: 6466, reset, restoring, {
                        viewModelScope.launch {
                            if (id == generation) _state.value = state.value.copy(prompt = true, status = "Enter TV code")
                        }
                    }, { viewModelScope.launch { ready() } })
                }
            } catch (e: Exception) {
                if (id != generation) return@launch
                android.util.Log.w("SmartRemote", "TV connection failed", e)
                when (e) {
                    is TimeoutCancellationException -> fail("TV code expired. Pair again.")
                    is CancellationException -> throw e
                    is javax.net.ssl.SSLException ->
                        fail("Wi-Fi authentication failed. Open Find TV and select Pair again over Wi-Fi.")
                    is SecurityException -> fail("Check app permissions in Settings.")
                    is java.net.NoRouteToHostException, is java.net.ConnectException ->
                        fail("TV is unreachable. Check that phone and TV share Wi-Fi, then tap Find TV.")
                    is java.net.SocketTimeoutException -> fail("TV timed out. Wake it and check its IP.")
                    is java.io.IOException -> fail("TV connection lost. Wake the TV and scan again.")
                    is java.security.GeneralSecurityException -> fail("Phone key unavailable. Pair again over Wi-Fi.")
                    else -> fail(e.message ?: "Connection failed. Try pairing again.")
                }
            }
        }
    }

    fun submit(code: String) {
        transport?.submit(code)
        _state.value = state.value.copy(prompt = false, status = "Checking TV code...")
    }

    fun send(command: RemoteCommand) {
        if (state.value.ready) keys?.trySend(command)
    }

    fun sendText(text: String, onSent: () -> Unit = {}) {
        val remote = transport ?: return
        if (!state.value.ready) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { remote.sendText(text) }.onSuccess {
                withContext(Dispatchers.Main.immediate) { if (transport === remote) onSent() }
            }.onFailure { error ->
                withContext(Dispatchers.Main.immediate) {
                    if (transport === remote) _state.value = state.value.copy(error = error.message ?: "TV keyboard unavailable")
                }
            }
        }
    }

    fun launchApp(appLink: String) {
        val remote = transport ?: return
        if (!state.value.ready) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { remote.launchApp(appLink) }.onFailure { error ->
                withContext(Dispatchers.Main.immediate) {
                    if (transport === remote) _state.value = state.value.copy(error = error.message ?: "App launch unavailable")
                }
            }
        }
    }

    override fun onCleared() {
        stopSession()
        stopScan()
        stopMonitoring()
        super.onCleared()
    }

    companion object {
        fun factory(application: Application): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    RemoteViewModel(application) as T
            }
    }
}
