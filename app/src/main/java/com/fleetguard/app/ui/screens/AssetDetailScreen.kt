@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fleetguard.app.data.AssetEntity
import com.fleetguard.app.data.DiagnosticEntity
import com.fleetguard.app.data.FuelLogEntity
import com.fleetguard.app.data.MaintenanceEntity
import com.fleetguard.app.obd.DtcCatalog
import com.fleetguard.app.plc.PlcClient
import com.fleetguard.app.ui.ChoiceChips
import com.fleetguard.app.ui.EmptyState
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.FgDialog
import com.fleetguard.app.ui.FgField
import com.fleetguard.app.ui.GhostButton
import com.fleetguard.app.ui.PrimaryButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.SectionLabel
import com.fleetguard.app.ui.severityColor
import com.fleetguard.app.ui.theme.StatusCritical
import com.fleetguard.app.ui.theme.StatusOk
import com.fleetguard.app.ui.theme.StatusWarn
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.ui.theme.TextTertiary
import com.fleetguard.app.util.Kinds
import com.fleetguard.app.util.Severity
import com.fleetguard.app.util.dec
import com.fleetguard.app.util.formatDate
import com.fleetguard.app.util.formatDateTime
import com.fleetguard.app.util.fuelStats
import com.fleetguard.app.util.isMachine
import com.fleetguard.app.util.km
import com.fleetguard.app.util.money
import com.fleetguard.app.util.serviceRemainingKm
import com.fleetguard.app.util.toNum
import com.fleetguard.app.vm.AppViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AssetDetailScreen(vm: AppViewModel, assetId: Long, onBack: () -> Unit, onAskAi: (Long) -> Unit) {
    val asset by remember(assetId) { vm.asset(assetId) }.collectAsStateWithLifecycle(initialValue = null)
    val a = asset
    var tab by remember { mutableIntStateOf(0) }
    var confirmDelete by remember { mutableStateOf(false) }
    var editKm by remember { mutableStateOf(false) }

    if (a == null) {
        Screen(title = "Activo", onBack = onBack) { pad ->
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Cargando…", color = TextSecondary)
            }
        }
        return
    }

    val machine = a.isMachine()
    val tabs = listOf("Mantenimiento", if (machine) "Monitoreo PLC" else "Combustible", "Diagnósticos")

    Screen(
        title = "${a.brand} ${a.model}",
        onBack = onBack,
        actions = {
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "Eliminar activo")
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            SummaryCard(a, onEditKm = { editKm = true })
            TabRow(
                selectedTabIndex = tab,
                containerColor = Color.Black,
                contentColor = Color.White
            ) {
                tabs.forEachIndexed { i, t ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t, fontSize = 13.sp, maxLines = 1) })
                }
            }
            when (tab) {
                0 -> MaintenanceTab(vm, a)
                1 -> if (machine) PlcTab(vm, a) else FuelTab(vm, a)
                else -> DiagnosticsTab(vm, a, onAskAi)
            }
        }
    }

    if (confirmDelete) {
        FgDialog(
            title = "Eliminar activo",
            onDismiss = { confirmDelete = false },
            confirmLabel = "Eliminar",
            onConfirm = {
                confirmDelete = false
                vm.deleteAsset(a.id)
                onBack()
            }
        ) {
            Text("Se borrarán también sus registros de mantenimiento, combustible y diagnósticos. Esta acción no se puede deshacer.", color = TextSecondary)
        }
    }

    if (editKm) {
        var value by remember { mutableStateOf(a.mileageKm.dec(0)) }
        FgDialog(
            title = if (machine) "Actualizar horas de uso" else "Actualizar kilometraje",
            onDismiss = { editKm = false },
            confirmLabel = "Guardar",
            onConfirm = {
                vm.updateAsset(a.copy(mileageKm = value.toNum()))
                editKm = false
            }
        ) {
            FgField(value, { value = it }, if (machine) "Horas" else "Kilometraje", keyboard = KeyboardType.Decimal)
        }
    }
}

@Composable
private fun SummaryCard(a: AssetEntity, onEditKm: () -> Unit) {
    val rem = serviceRemainingKm(a)
    FgCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(
            "${Kinds.label(a.kind)}${a.year?.let { " · $it" } ?: ""}${if (a.plate.isNotBlank()) " · ${a.plate}" else ""}",
            color = TextSecondary,
            fontSize = 13.sp
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(if (a.isMachine()) "HORAS" else "KILOMETRAJE", fontSize = 11.sp, color = TextTertiary)
                Text(a.mileageKm.km(), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("PRÓXIMO SERVICIO", fontSize = 11.sp, color = TextTertiary)
                Text(
                    when {
                        rem == null -> "—"
                        rem < 0 -> "Vencido (${(-rem).km()})"
                        else -> "En ${rem.km()}"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = when {
                        rem == null -> Color.White
                        rem < 0 -> StatusCritical
                        rem <= 500 -> StatusWarn
                        else -> StatusOk
                    }
                )
            }
        }
        TextButton(onClick = onEditKm) { Text("Actualizar valor", color = Color.White) }
    }
}

// ----------------------------------------------------------------- MANTENIMIENTO

@Composable
private fun MaintenanceTab(vm: AppViewModel, a: AssetEntity) {
    val list by remember(a.id) { vm.maintenance(a.id) }.collectAsStateWithLifecycle(emptyList())
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { PrimaryButton("Registrar falla o cambio de parte") { showDialog = true } }
        if (list.isEmpty()) {
            item { Text("Sin registros todavía.", color = TextSecondary) }
        }
        items(list, key = { it.id }) { m ->
            FgCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(m.title, fontWeight = FontWeight.SemiBold, color = severityColor(m.severity))
                        Text(
                            "${Severity.label(m.severity)} · ${formatDate(m.createdAt)}" +
                                (if (m.preventive) " · Preventivo" else ""),
                            fontSize = 12.sp,
                            color = TextTertiary
                        )
                    }
                    IconButton(onClick = { vm.setResolved(m.id, !m.resolved) }) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Marcar resuelto",
                            tint = if (m.resolved) StatusOk else TextTertiary
                        )
                    }
                    IconButton(onClick = { vm.deleteMaintenance(m.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = TextTertiary)
                    }
                }
                if (m.description.isNotBlank()) Text(m.description, color = TextSecondary, fontSize = 14.sp)
                if (m.part.isNotBlank()) Text("Parte: ${m.part}", color = TextSecondary, fontSize = 13.sp)
                if (m.costUsd > 0) Text("Costo: ${money(m.costUsd)}", color = TextSecondary, fontSize = 13.sp)
            }
        }
    }

    if (showDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var part by remember { mutableStateOf("") }
        var cost by remember { mutableStateOf("") }
        var mileage by remember { mutableStateOf(a.mileageKm.dec(0)) }
        var severity by remember { mutableStateOf(Severity.INFO) }
        var preventive by remember { mutableStateOf(false) }
        FgDialog(
            title = "Nuevo registro",
            onDismiss = { showDialog = false },
            confirmLabel = "Guardar",
            confirmEnabled = title.isNotBlank(),
            onConfirm = {
                vm.addMaintenance(
                    MaintenanceEntity(
                        assetId = a.id,
                        title = title.trim(),
                        description = desc.trim(),
                        part = part.trim(),
                        costUsd = cost.toNum(),
                        severity = severity,
                        resolved = false,
                        preventive = preventive,
                        mileageKm = mileage.toNum(),
                        createdAt = System.currentTimeMillis()
                    )
                )
                showDialog = false
            }
        ) {
            FgField(title, { title = it }, "Título (ej. Cambio de pastillas)")
            FgField(desc, { desc = it }, "Descripción", singleLine = false, minLines = 2)
            FgField(part, { part = it }, "Parte reemplazada (opcional)")
            FgField(cost, { cost = it }, "Costo en USD (opcional)", keyboard = KeyboardType.Decimal)
            FgField(mileage, { mileage = it }, "Kilometraje / horas", keyboard = KeyboardType.Decimal)
            SectionLabel("SEVERIDAD")
            ChoiceChips(Severity.all.map { it to Severity.label(it) }, severity, { severity = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = preventive, onCheckedChange = { preventive = it })
                Text("Servicio preventivo (reinicia el contador)", fontSize = 13.sp)
            }
        }
    }
}

// ----------------------------------------------------------------- COMBUSTIBLE

@Composable
private fun FuelTab(vm: AppViewModel, a: AssetEntity) {
    val logs by remember(a.id) { vm.fuel(a.id) }.collectAsStateWithLifecycle(emptyList())
    val stats = fuelStats(logs)
    var showDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { PrimaryButton("Registrar tanqueada") { showDialog = true } }
        item {
            FgCard(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("CONSUMO PROMEDIO", fontSize = 11.sp, color = TextTertiary)
                        Text(stats.kmPerLiter?.let { "${it.dec(1)} km/L" } ?: "—", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("COSTO POR KM", fontSize = 11.sp, color = TextTertiary)
                        Text(stats.costPerKm?.let { money(it) } ?: "—", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Text("Total gastado: ${money(stats.totalSpent)}", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
                if (stats.kmPerLiter == null) {
                    Text("Registra al menos 2 tanqueadas con kilometraje para calcular el consumo.", color = TextTertiary, fontSize = 12.sp)
                }
            }
        }
        items(logs, key = { it.id }) { f ->
            FgCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${f.liters.dec(1)} L · ${money(f.liters * f.pricePerLiter)}", fontWeight = FontWeight.SemiBold)
                        Text(
                            "${formatDate(f.createdAt)}" +
                                (if (f.mileageKm > 0) " · ${f.mileageKm.km()} km" else "") +
                                (if (f.station.isNotBlank()) " · ${f.station}" else ""),
                            fontSize = 12.sp,
                            color = TextTertiary
                        )
                    }
                    IconButton(onClick = { vm.deleteFuel(f.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = TextTertiary)
                    }
                }
            }
        }
    }

    if (showDialog) {
        var liters by remember { mutableStateOf("") }
        var price by remember { mutableStateOf("") }
        var mileage by remember { mutableStateOf(if (a.mileageKm > 0) a.mileageKm.dec(0) else "") }
        var station by remember { mutableStateOf("") }
        FgDialog(
            title = "Nueva tanqueada",
            onDismiss = { showDialog = false },
            confirmLabel = "Guardar",
            confirmEnabled = liters.toNum() > 0,
            onConfirm = {
                vm.addFuel(
                    FuelLogEntity(
                        assetId = a.id,
                        liters = liters.toNum(),
                        pricePerLiter = price.toNum(),
                        mileageKm = mileage.toNum(),
                        station = station.trim(),
                        createdAt = System.currentTimeMillis()
                    )
                )
                showDialog = false
            }
        ) {
            FgField(liters, { liters = it }, "Litros", keyboard = KeyboardType.Decimal)
            FgField(price, { price = it }, "Precio por litro (USD)", keyboard = KeyboardType.Decimal)
            FgField(mileage, { mileage = it }, "Kilometraje actual", keyboard = KeyboardType.Decimal)
            FgField(station, { station = it }, "Estación (opcional)")
        }
    }
}

// ----------------------------------------------------------------- PLC

@Composable
private fun PlcTab(vm: AppViewModel, a: AssetEntity) {
    var data by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(false) }
    var lastUpdate by remember { mutableStateOf<Long?>(null) }
    var showConfig by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        PlcClient.fetch(a.plcUrl, a.plcToken)
            .onSuccess {
                data = it
                error = null
                lastUpdate = System.currentTimeMillis()
            }
            .onFailure { e -> error = e.message ?: "No se pudo leer el PLC" }
        loading = false
    }

    LaunchedEffect(auto, a.plcUrl, a.plcToken) {
        if (auto && a.plcUrl.isNotBlank()) {
            while (true) {
                load()
                delay(5000)
            }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FgCard(Modifier.fillMaxWidth()) {
                SectionLabel("ENDPOINT")
                Text(a.plcUrl.ifBlank { "Sin configurar" }, color = if (a.plcUrl.isBlank()) StatusWarn else Color.White, fontSize = 14.sp)
                TextButton(onClick = { showConfig = true }) { Text("Configurar endpoint", color = Color.White) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                PrimaryButton(
                    text = if (loading) "Leyendo…" else "Leer ahora",
                    modifier = Modifier.weight(1f),
                    enabled = a.plcUrl.isNotBlank() && !loading
                ) { scope.launch { load() } }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Auto 5 s", fontSize = 11.sp, color = TextTertiary)
                    Switch(checked = auto, onCheckedChange = { auto = it }, enabled = a.plcUrl.isNotBlank())
                }
            }
        }
        error?.let { msg -> item { Text(msg, color = StatusCritical, fontSize = 13.sp) } }
        if (data.isNotEmpty()) {
            item {
                SectionLabel("LECTURAS${lastUpdate?.let { " · ${formatDateTime(it)}" } ?: ""}")
            }
            items(data) { (k, v) ->
                FgCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(k, color = TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        Text(v, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            item {
                GhostButton("Guardar lectura en el historial") {
                    vm.saveDiagnostic(
                        DiagnosticEntity(
                            assetId = a.id,
                            source = "PLC",
                            dtcCodes = "",
                            readings = data.joinToString("\n") { "${it.first}: ${it.second}" },
                            aiSummary = "",
                            createdAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
    }

    if (showConfig) {
        var url by remember { mutableStateOf(a.plcUrl) }
        var token by remember { mutableStateOf(a.plcToken) }
        FgDialog(
            title = "Endpoint del PLC",
            onDismiss = { showConfig = false },
            confirmLabel = "Guardar",
            onConfirm = {
                vm.updateAsset(a.copy(plcUrl = url.trim(), plcToken = token.trim()))
                showConfig = false
            }
        ) {
            FgField(url, { url = it }, "URL (http://IP/api/...)", keyboard = KeyboardType.Uri)
            FgField(token, { token = it }, "Token Bearer (opcional)", password = true)
            Text("El endpoint debe responder JSON (GET). Los valores se muestran aplanados.", color = TextTertiary, fontSize = 12.sp)
        }
    }
}

// ----------------------------------------------------------------- DIAGNÓSTICOS

@Composable
private fun DiagnosticsTab(vm: AppViewModel, a: AssetEntity, onAskAi: (Long) -> Unit) {
    val list by remember(a.id) { vm.diagnostics(a.id) }.collectAsStateWithLifecycle(emptyList())

    LazyColumn(
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { PrimaryButton("Consultar al mecánico virtual") { onAskAi(a.id) } }
        if (list.isEmpty()) {
            item {
                Text(
                    if (a.isMachine()) "Guarda lecturas desde la pestaña de monitoreo PLC."
                    else "Escanea con OBD-II y guarda el diagnóstico para verlo aquí.",
                    color = TextSecondary
                )
            }
        }
        items(list, key = { it.id }) { d ->
            FgCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${d.source} · ${formatDateTime(d.createdAt)}", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    IconButton(onClick = { vm.deleteDiagnostic(d.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Eliminar", tint = TextTertiary)
                    }
                }
                if (d.dtcCodes.isNotBlank()) {
                    for (c in d.dtcCodes.split(",")) {
                        Text("$c — ${DtcCatalog.describe(c)}", color = StatusWarn, fontSize = 13.sp)
                    }
                } else if (d.source == "OBD") {
                    Text("Sin códigos de falla", color = StatusOk, fontSize = 13.sp)
                }
                if (d.readings.isNotBlank()) {
                    Text(d.readings, color = TextSecondary, fontSize = 12.sp, maxLines = 8)
                }
            }
        }
    }
}
