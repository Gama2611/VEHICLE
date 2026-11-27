package com.fleetguard.app.vm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fleetguard.app.FleetGuardApp
import com.fleetguard.app.data.DiagnosticEntity
import com.fleetguard.app.obd.ObdClient
import com.fleetguard.app.obd.Pid
import com.fleetguard.app.obd.label
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ObdUi(
    val status: String = "Desconectado",
    val connected: Boolean = false,
    val busy: Boolean = false,
    val dtcsRead: Boolean = false,
    val dtcs: List<String> = emptyList(),
    val live: Map<String, String> = emptyMap(),
    val liveOn: Boolean = false,
    val error: String? = null
)

class ObdViewModel(app: Application) : AndroidViewModel(app) {
    private val dao = (app as FleetGuardApp).db.dao()
    private val client = ObdClient()
    private val _ui = MutableStateFlow(ObdUi())
    val ui: StateFlow<ObdUi> = _ui.asStateFlow()
    private var liveJob: Job? = null

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(getApplication<Application>(), Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<BluetoothDevice> {
        if (!hasPermission()) return emptyList()
        val mgr = getApplication<Application>().getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return try {
            mgr?.adapter?.bondedDevices?.toList() ?: emptyList()
        } catch (e: SecurityException) {
            emptyList()
        }
    }

    fun connect(device: BluetoothDevice) {
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, status = "Conectando…", error = null) }
            val result = client.connect(device)
            result.onSuccess {
                _ui.update { s -> s.copy(busy = false, connected = true, status = "Conectado a ${device.label()}") }
            }.onFailure { e ->
                _ui.update { s ->
                    s.copy(busy = false, connected = false, status = "Desconectado", error = e.message ?: "No se pudo conectar")
                }
            }
        }
    }

    fun readDtcs() {
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, error = null) }
            val r = client.readDtcs()
            r.onSuccess { codes ->
                _ui.update { s -> s.copy(busy = false, dtcs = codes, dtcsRead = true) }
            }.onFailure { e ->
                _ui.update { s -> s.copy(busy = false, error = e.message ?: "Error leyendo códigos") }
            }
        }
    }

    fun clearDtcs() {
        viewModelScope.launch {
            _ui.update { it.copy(busy = true, error = null) }
            val r = client.clearDtcs()
            r.onSuccess { ok ->
                _ui.update { s ->
                    s.copy(
                        busy = false,
                        dtcs = if (ok) emptyList() else s.dtcs,
                        dtcsRead = ok || s.dtcsRead,
                        error = if (ok) null else "El vehículo no confirmó el borrado."
                    )
                }
            }.onFailure { e ->
                _ui.update { s -> s.copy(busy = false, error = e.message ?: "Error borrando códigos") }
            }
        }
    }

    fun toggleLive() {
        if (liveJob?.isActive == true) {
            liveJob?.cancel()
            _ui.update { it.copy(liveOn = false) }
            return
        }
        _ui.update { it.copy(liveOn = true, error = null) }
        liveJob = viewModelScope.launch {
            while (isActive) {
                val map = LinkedHashMap<String, String>(_ui.value.live)
                var failed = false
                for (p in Pid.values()) {
                    val r = client.readPid(p)
                    if (r.isFailure) {
                        failed = true
                        break
                    }
                    val v = r.getOrNull()
                    if (v != null) map[p.label] = String.format("%.0f %s", v, p.unit)
                }
                _ui.update { it.copy(live = map) }
                if (failed) {
                    _ui.update { it.copy(liveOn = false, connected = false, status = "Desconectado", error = "Se perdió la conexión con el adaptador.") }
                    break
                }
                delay(400)
            }
        }
    }

    fun saveDiagnostic(assetId: Long, onSaved: () -> Unit) {
        viewModelScope.launch {
            val s = _ui.value
            dao.insertDiagnostic(
                DiagnosticEntity(
                    assetId = assetId,
                    source = "OBD",
                    dtcCodes = s.dtcs.joinToString(","),
                    readings = s.live.entries.joinToString("; ") { "${it.key}: ${it.value}" },
                    aiSummary = "",
                    createdAt = System.currentTimeMillis()
                )
            )
            onSaved()
        }
    }

    fun disconnect() {
        liveJob?.cancel()
        client.close()
        _ui.value = ObdUi()
    }

    override fun onCleared() {
        liveJob?.cancel()
        client.close()
    }
}
