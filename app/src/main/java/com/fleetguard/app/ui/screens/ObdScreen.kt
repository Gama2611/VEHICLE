@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fleetguard.app.obd.DtcCatalog
import com.fleetguard.app.obd.label
import com.fleetguard.app.ui.ChoiceChips
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.FgDialog
import com.fleetguard.app.ui.GhostButton
import com.fleetguard.app.ui.PrimaryButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.SectionLabel
import com.fleetguard.app.ui.theme.StatusCritical
import com.fleetguard.app.ui.theme.StatusOk
import com.fleetguard.app.ui.theme.StatusWarn
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.ui.theme.TextTertiary
import com.fleetguard.app.util.Kinds
import com.fleetguard.app.vm.AppViewModel
import com.fleetguard.app.vm.ObdViewModel

@Composable
fun ObdScreen(vm: ObdViewModel, appVm: AppViewModel, onAskAi: (Long) -> Unit) {
    val ctx = LocalContext.current
    val ui by vm.ui.collectAsStateWithLifecycle()
    val assets by appVm.assets.collectAsStateWithLifecycle()
    val vehicles = assets.filter { it.kind != Kinds.MACHINE }
    var selId by remember { mutableStateOf<Long?>(null) }
    val sel = selId ?: vehicles.firstOrNull()?.id
    var granted by remember { mutableStateOf(vm.hasPermission()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    var devices by remember { mutableStateOf<List<BluetoothDevice>>(emptyList()) }
    var confirmClear by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(granted) {
        if (granted) devices = vm.pairedDevices()
    }

    Screen(title = "Diagnóstico OBD-II") { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!granted) {
                FgCard(Modifier.fillMaxWidth()) {
                    Text("Permiso de Bluetooth", fontWeight = FontWeight.SemiBold)
                    Text("Necesario para comunicarte con tu adaptador OBD-II (ELM327).", color = TextSecondary, fontSize = 14.sp)
                }
                PrimaryButton("Conceder permiso") { launcher.launch(Manifest.permission.BLUETOOTH_CONNECT) }
            } else if (!ui.connected) {
                Text("Conecta tu adaptador", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(
                    "1) Conecta el adaptador ELM327 al puerto OBD-II del vehículo.\n" +
                        "2) Pon la llave en ON o enciende el motor.\n" +
                        "3) Empareja el adaptador en Ajustes de Bluetooth (PIN 1234 o 0000) y elígelo aquí.",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
                SectionLabel("ADAPTADORES EMPAREJADOS")
                if (devices.isEmpty()) {
                    Text("No hay dispositivos emparejados.", color = TextSecondary, fontSize = 14.sp)
                }
                devices.forEach { d ->
                    FgCard(Modifier.fillMaxWidth(), onClick = { if (!ui.busy) vm.connect(d) }) {
                        Text(d.label(), fontWeight = FontWeight.SemiBold)
                        Text(d.address, fontSize = 12.sp, color = TextTertiary)
                    }
                }
                GhostButton("Actualizar lista") { devices = vm.pairedDevices() }
                GhostButton("Abrir ajustes de Bluetooth") {
                    ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                if (ui.busy) Text("Conectando… puede tardar hasta 15 segundos.", color = StatusWarn, fontSize = 13.sp)
            } else {
                FgCard(Modifier.fillMaxWidth()) {
                    Text(ui.status, color = StatusOk, fontWeight = FontWeight.SemiBold)
                }
                PrimaryButton("Leer códigos de falla (DTC)", enabled = !ui.busy) { vm.readDtcs() }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GhostButton(
                        if (ui.liveOn) "Detener datos en vivo" else "Datos en vivo",
                        modifier = Modifier.weight(1f)
                    ) { vm.toggleLive() }
                    GhostButton("Borrar códigos", modifier = Modifier.weight(1f), enabled = !ui.busy) { confirmClear = true }
                }

                if (ui.dtcsRead) {
                    SectionLabel("CÓDIGOS DE FALLA")
                    FgCard(Modifier.fillMaxWidth()) {
                        if (ui.dtcs.isEmpty()) {
                            Text("✔ Sin códigos de falla almacenados", color = StatusOk)
                        } else {
                            ui.dtcs.forEach { c ->
                                Text(c, fontWeight = FontWeight.Bold, color = StatusWarn)
                                Text(DtcCatalog.describe(c), color = TextSecondary, fontSize = 13.sp)
                            }
                        }
                    }
                }

                if (ui.live.isNotEmpty()) {
                    SectionLabel("DATOS EN VIVO")
                    ui.live.entries.toList().chunked(2).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (k, v) ->
                                FgCard(Modifier.weight(1f)) {
                                    Text(k, fontSize = 11.sp, color = TextTertiary)
                                    Text(v, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            if (row.size == 1) Column(Modifier.weight(1f)) {}
                        }
                    }
                }

                SectionLabel("GUARDAR EN EL HISTORIAL")
                if (vehicles.isEmpty()) {
                    Text("Registra un vehículo en la pestaña Activos para guardar diagnósticos.", color = TextSecondary, fontSize = 14.sp)
                } else {
                    ChoiceChips(
                        options = vehicles.map { it.id.toString() to "${it.brand} ${it.model}" },
                        selected = sel?.toString(),
                        onSelect = { selId = it.toLongOrNull() }
                    )
                    GhostButton("Guardar diagnóstico", enabled = sel != null && (ui.dtcsRead || ui.live.isNotEmpty())) {
                        sel?.let { id -> vm.saveDiagnostic(id) { saved = true } }
                    }
                    PrimaryButton("Guardar y consultar a la IA", enabled = sel != null && (ui.dtcsRead || ui.live.isNotEmpty())) {
                        sel?.let { id -> vm.saveDiagnostic(id) { onAskAi(id) } }
                    }
                    if (saved) Text("✔ Diagnóstico guardado", color = StatusOk, fontSize = 13.sp)
                }
                GhostButton("Desconectar") { vm.disconnect() }
            }

            ui.error?.let { Text(it, color = StatusCritical, fontSize = 13.sp) }
        }
    }

    if (confirmClear) {
        FgDialog(
            title = "Borrar códigos de falla",
            onDismiss = { confirmClear = false },
            confirmLabel = "Borrar",
            onConfirm = {
                confirmClear = false
                vm.clearDtcs()
            }
        ) {
            Text(
                "Esto apaga la luz de check engine y borra los datos de congelamiento. " +
                    "Si la falla persiste, el código volverá a aparecer. Anota los códigos antes de borrar.",
                color = TextSecondary
            )
        }
    }
}
