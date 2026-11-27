@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fleetguard.app.ai.AiProvider
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.FgField
import com.fleetguard.app.ui.GhostButton
import com.fleetguard.app.ui.PrimaryButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.SectionLabel
import com.fleetguard.app.ui.theme.StatusCritical
import com.fleetguard.app.ui.theme.StatusOk
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.ui.theme.TextTertiary
import com.fleetguard.app.vm.AiViewModel

@Composable
fun SettingsScreen(ai: AiViewModel, onPlans: () -> Unit) {
    val active by ai.provider.collectAsStateWithLifecycle()
    val tests by ai.testResults.collectAsStateWithLifecycle()
    val testing by ai.testing.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val version = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "1.0.0"
    }

    Screen(title = "Ajustes") { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { SectionLabel("INTELIGENCIA ARTIFICIAL") }
            item {
                Text(
                    "Usa tu propia clave de API. Se guarda cifrada en este teléfono y solo se envía al proveedor que elijas.",
                    color = TextSecondary,
                    fontSize = 14.sp
                )
            }
            items(AiProvider.values().toList(), key = { it.id }) { p ->
                ProviderCard(
                    p = p,
                    isActive = active == p,
                    testMessage = tests[p.id],
                    isTesting = p.id in testing,
                    ai = ai
                )
            }
            item { SectionLabel("CUENTA") }
            item {
                FgCard(Modifier.fillMaxWidth(), onClick = onPlans) {
                    Text("Planes y suscripción", fontWeight = FontWeight.SemiBold)
                    Text("Individual o empresarial", color = TextTertiary, fontSize = 13.sp)
                }
            }
            item { Text("FleetGuard v$version", color = TextTertiary, fontSize = 12.sp) }
        }
    }
}

@Composable
private fun ProviderCard(p: AiProvider, isActive: Boolean, testMessage: String?, isTesting: Boolean, ai: AiViewModel) {
    var key by remember(p) { mutableStateOf(ai.apiKey(p)) }
    var model by remember(p) { mutableStateOf(ai.model(p)) }
    val uri = LocalUriHandler.current

    FgCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = isActive, onClick = { ai.setProvider(p) })
            Text(p.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (ai.hasKey(p)) Text("Configurado", color = StatusOk, fontSize = 12.sp)
        }
        FgField(key, { key = it }, "Clave de API (${p.keyHint})", password = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        FgField(model, { model = it }, "Modelo", modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Text(
            "Los nombres de modelo cambian con el tiempo: si el proveedor responde que el modelo no existe, cámbialo aquí.",
            color = TextTertiary,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Guardar", modifier = Modifier.weight(1f)) {
                ai.saveConfig(p, key, model.ifBlank { p.defaultModel })
            }
            GhostButton(if (isTesting) "Probando…" else "Probar", modifier = Modifier.weight(1f), enabled = !isTesting && key.isNotBlank()) {
                ai.testConnection(p, key, model)
            }
        }
        testMessage?.let {
            Text(
                it,
                color = if (it.startsWith("✔")) StatusOk else StatusCritical,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        GhostButton("Obtener clave de ${p.shortName}", modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            uri.openUri(p.keyUrl)
        }
    }
}
