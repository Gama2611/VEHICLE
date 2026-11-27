package com.fleetguard.app.vm

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fleetguard.app.FleetGuardApp
import com.fleetguard.app.ai.AiClient
import com.fleetguard.app.ai.AiProvider
import com.fleetguard.app.ai.ChatMsg
import com.fleetguard.app.obd.DtcCatalog
import com.fleetguard.app.util.Kinds
import com.fleetguard.app.util.formatDate
import com.fleetguard.app.util.km
import com.fleetguard.app.util.serviceRemainingKm
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class AiViewModel(app: Application) : AndroidViewModel(app) {
    private val fg = app as FleetGuardApp
    private val dao = fg.db.dao()
    private val settings = fg.settings

    private val _provider = MutableStateFlow(settings.activeProvider)
    val provider: StateFlow<AiProvider> = _provider.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMsg>>(emptyList())
    val messages: StateFlow<List<ChatMsg>> = _messages.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    private val _configVersion = MutableStateFlow(0)
    val configVersion: StateFlow<Int> = _configVersion.asStateFlow()

    private val _testResults = MutableStateFlow<Map<String, String>>(emptyMap())
    val testResults: StateFlow<Map<String, String>> = _testResults.asStateFlow()

    private val _testing = MutableStateFlow<Set<String>>(emptySet())
    val testing: StateFlow<Set<String>> = _testing.asStateFlow()

    fun setProvider(p: AiProvider) {
        settings.activeProvider = p
        _provider.value = p
    }

    fun hasKey(p: AiProvider): Boolean = settings.apiKey(p).isNotBlank()
    fun apiKey(p: AiProvider): String = settings.apiKey(p)
    fun model(p: AiProvider): String = settings.model(p)

    fun saveConfig(p: AiProvider, key: String, model: String) {
        settings.setApiKey(p, key.trim())
        settings.setModel(p, model.trim())
        _configVersion.update { it + 1 }
    }

    fun clearChat() {
        _messages.value = emptyList()
        _error.value = null
    }

    fun testConnection(p: AiProvider, key: String, model: String) {
        viewModelScope.launch {
            _testing.update { s -> s + p.id }
            val r = AiClient.chat(
                p, key.trim(), model.trim().ifBlank { p.defaultModel },
                "Responde solo con la palabra OK.", listOf(ChatMsg("user", "Hola"))
            )
            val msg = r.fold(
                onSuccess = { "✔ Conexión correcta" },
                onFailure = { e -> "✖ ${e.message ?: "Error"}" }
            )
            _testResults.update { m -> m + (p.id to msg) }
            _testing.update { s -> s - p.id }
        }
    }

    fun send(text: String, assetId: Long?) {
        val t = text.trim()
        if (t.isEmpty() || _loading.value) return
        _messages.update { list -> list + ChatMsg("user", t) }
        _loading.value = true
        _error.value = null
        viewModelScope.launch {
            val p = _provider.value
            val system = buildSystemPrompt(assetId)
            val r = AiClient.chat(p, settings.apiKey(p), settings.model(p), system, _messages.value)
            r.onSuccess { reply ->
                _messages.update { list -> list + ChatMsg("assistant", reply) }
            }.onFailure { e ->
                _error.value = e.message ?: "Error desconocido"
            }
            _loading.value = false
        }
    }

    private suspend fun buildSystemPrompt(assetId: Long?): String {
        val sb = StringBuilder()
        sb.appendLine(
            "Eres \"Mecánico Virtual\", asistente experto en diagnóstico y mantenimiento de vehículos " +
                "(carros, motos, camiones, gandolas) y maquinaria industrial con PLC. Responde siempre en español, " +
                "claro y concreto. Indica la gravedad (no urgente / revisar pronto / detener y acudir a taller), " +
                "las causas probables ordenadas por probabilidad y pasos de verificación. Si faltan datos, pídelos. " +
                "No inventes valores. Eres orientativo y no reemplazas la inspección presencial de un técnico."
        )
        if (assetId != null) {
            val a = dao.assetOnce(assetId)
            if (a != null) {
                sb.appendLine()
                sb.appendLine("CONTEXTO DEL ACTIVO:")
                sb.appendLine("- Tipo: ${Kinds.label(a.kind)}; ${a.brand} ${a.model} ${a.year ?: ""}".trim())
                if (a.plate.isNotBlank()) sb.appendLine("- Placa/serial: ${a.plate}")
                sb.appendLine("- Kilometraje/horas actuales: ${a.mileageKm.km()}")
                serviceRemainingKm(a)?.let { sb.appendLine("- Para el próximo servicio preventivo faltan: ${it.km()} (negativo = vencido)") }
                val ms = dao.recentMaintenance(assetId, 8)
                if (ms.isNotEmpty()) {
                    sb.appendLine("- Últimos registros de mantenimiento:")
                    for (m in ms) {
                        sb.appendLine(
                            "  * ${formatDate(m.createdAt)}: ${m.title} (${m.severity}" +
                                (if (m.part.isNotBlank()) ", parte: ${m.part}" else "") +
                                ", ${if (m.resolved) "resuelto" else "abierto"})"
                        )
                    }
                }
                val d = dao.lastDiagnostic(assetId)
                if (d != null) {
                    sb.appendLine("- Último diagnóstico (${d.source}, ${formatDate(d.createdAt)}):")
                    if (d.dtcCodes.isNotBlank()) {
                        for (c in d.dtcCodes.split(",")) sb.appendLine("  * $c: ${DtcCatalog.describe(c)}")
                    } else if (d.source == "OBD") {
                        sb.appendLine("  * Sin códigos de falla almacenados")
                    }
                    if (d.readings.isNotBlank()) sb.appendLine("  * Lecturas: ${d.readings.take(800)}")
                }
            }
        }
        return sb.toString()
    }
}
