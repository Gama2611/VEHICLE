@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fleetguard.app.ui.FgCard
import com.fleetguard.app.ui.FgDialog
import com.fleetguard.app.ui.PrimaryButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.theme.TextSecondary
import com.fleetguard.app.ui.theme.TextTertiary

// Precios de referencia: ajústalos a tu estrategia comercial.
private const val PRICE_INDIVIDUAL = "$2.99 / mes"
private const val PRICE_COMPANY = "$29.99 / mes"

@Composable
fun PlansScreen(onBack: () -> Unit) {
    var dialog by remember { mutableStateOf(false) }

    Screen(title = "Planes", onBack = onBack) { pad ->
        LazyColumn(
            Modifier.padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                PlanCard(
                    name = "Individual",
                    price = PRICE_INDIVIDUAL,
                    features = listOf(
                        "Carros, motos, camiones y gandolas",
                        "Historial de fallas, partes y combustible",
                        "Escaneo OBD-II y mecánico virtual con IA",
                        "Recordatorios de servicio"
                    ),
                    onSubscribe = { dialog = true }
                )
            }
            item {
                PlanCard(
                    name = "Empresa",
                    price = PRICE_COMPANY,
                    features = listOf(
                        "Todo lo del plan Individual",
                        "Máquinas industriales y monitoreo PLC",
                        "Roles: técnico, supervisor y gerente",
                        "Flota y planta ilimitadas",
                        "Soporte prioritario"
                    ),
                    onSubscribe = { dialog = true }
                )
            }
            item {
                Text(
                    "Mientras se habilita el cobro con Google Play Billing, todas las funciones están disponibles sin costo.",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (dialog) {
        FgDialog(
            title = "Suscripción",
            onDismiss = { dialog = false },
            confirmLabel = "Entendido",
            onConfirm = { dialog = false }
        ) {
            Text(
                "El cobro de suscripciones se activará al publicar la app en Google Play (Google Play Billing). " +
                    "Por ahora no se realiza ningún cargo.",
                color = TextSecondary
            )
        }
    }
}

@Composable
private fun PlanCard(name: String, price: String, features: List<String>, onSubscribe: () -> Unit) {
    FgCard(Modifier.fillMaxWidth()) {
        Text(name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(price, color = TextSecondary, modifier = Modifier.padding(bottom = 10.dp))
        features.forEach { Text("• $it", fontSize = 14.sp, modifier = Modifier.padding(vertical = 2.dp)) }
        PrimaryButton("Elegir $name", modifier = Modifier.fillMaxWidth().padding(top = 12.dp), onClick = onSubscribe)
    }
}
