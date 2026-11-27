@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.SectionLabel
import com.fleetguard.app.ui.StatTile
import com.fleetguard.app.ui.severityColor
import com.fleetguard.app.ui.theme.StatusCritical
import com.fleetguard.app.ui.theme.StatusWarn
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.ui.theme.TextTertiary
import com.fleetguard.app.util.Kinds
import com.fleetguard.app.util.Severity
import com.fleetguard.app.util.km
import com.fleetguard.app.util.money
import com.fleetguard.app.util.serviceRemainingKm
import com.fleetguard.app.util.startOfMonth
import com.fleetguard.app.vm.AppViewModel

@Composable
fun HomeScreen(
    vm: AppViewModel,
    onOpenAsset: (Long) -> Unit,
    onGoto: (String) -> Unit,
    onPlans: () -> Unit
) {
    val assets by vm.assets.collectAsStateWithLifecycle()
    val open by vm.openIssues.collectAsStateWithLifecycle()
    val fuel by vm.allFuel.collectAsStateWithLifecycle()

    val monthStart = remember { startOfMonth() }
    val spend = fuel.filter { it.createdAt >= monthStart }.sumOf { it.liters * it.pricePerLiter }
    val byId = assets.associateBy { it.id }
    val due = assets.filter { a -> (serviceRemainingKm(a) ?: Double.MAX_VALUE) <= 500.0 }
    val attention = open.filter { it.severity == Severity.CRITICO || it.severity == Severity.ADVERTENCIA }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text("FleetGuard", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text("Estado general de tus vehículos y máquinas", color = TextSecondary)
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("VEHÍCULOS", "${assets.count { it.kind != Kinds.MACHINE }}", Modifier.weight(1f))
                StatTile("MÁQUINAS", "${assets.count { it.kind == Kinds.MACHINE }}", Modifier.weight(1f))
            }
        }
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile(
                    "FALLAS ABIERTAS", "${open.size}", Modifier.weight(1f),
                    accent = if (open.isNotEmpty()) StatusWarn else null
                )
                StatTile("COMBUSTIBLE (MES)", money(spend), Modifier.weight(1f))
            }
        }

        if (due.isNotEmpty()) {
            item { SectionLabel("SERVICIOS PRÓXIMOS") }
            items(due, key = { "due${it.id}" }) { a ->
                val rem = serviceRemainingKm(a) ?: 0.0
                FgCard(Modifier.fillMaxWidth(), onClick = { onOpenAsset(a.id) }) {
                    Text("${a.brand} ${a.model}", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (rem < 0) "Servicio vencido por ${(-rem).km()}" else "Faltan ${rem.km()} para el servicio",
                        color = if (rem < 0) StatusCritical else StatusWarn,
                        fontSize = 13.sp
                    )
                }
            }
        }

        if (attention.isNotEmpty()) {
            item { SectionLabel("REQUIEREN ATENCIÓN") }
            items(attention.take(5), key = { "iss${it.id}" }) { m ->
                val a = byId[m.assetId]
                FgCard(Modifier.fillMaxWidth(), onClick = { onOpenAsset(m.assetId) }) {
                    Text(m.title, fontWeight = FontWeight.SemiBold, color = severityColor(m.severity))
                    Text(
                        if (a != null) "${a.brand} ${a.model}" else "Activo",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
        }

        item { SectionLabel("ACCESOS RÁPIDOS") }
        item { QuickAction("Mis activos", "Vehículos y máquinas, fallas y consumo") { onGoto("assets") } }
        item { QuickAction("Escanear OBD-II", "Leer códigos de falla y datos en vivo") { onGoto("obd") } }
        item { QuickAction("Mecánico virtual", "Consulta con IA sobre tu vehículo") { onGoto("ai") } }
        item { QuickAction("Planes y suscripción", "Individual o empresarial") { onPlans() } }
    }
}

@Composable
private fun QuickAction(title: String, subtitle: String, onClick: () -> Unit) {
    FgCard(Modifier.fillMaxWidth(), onClick = onClick) {
        Text(title, fontWeight = FontWeight.SemiBold, color = Color.White)
        Text(subtitle, fontSize = 13.sp, color = TextTertiary)
    }
}
