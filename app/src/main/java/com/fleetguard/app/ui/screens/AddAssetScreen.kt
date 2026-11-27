@file:OptIn(ExperimentalMaterial3Api::class)

package com.fleetguard.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fleetguard.app.data.AssetEntity
import com.fleetguard.app.ui.ChoiceChips
import com.fleetguard.app.ui.FgField
import com.fleetguard.app.ui.PrimaryButton
import com.fleetguard.app.ui.Screen
import com.fleetguard.app.ui.SectionLabel
import com.fleetguard.app.util.Kinds
import com.fleetguard.app.util.toNum
import com.fleetguard.app.vm.AppViewModel

@Composable
fun AddAssetScreen(vm: AppViewModel, onBack: () -> Unit) {
    var kind by remember { mutableStateOf("CARRO") }
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var plate by remember { mutableStateOf("") }
    var vin by remember { mutableStateOf("") }
    var mileage by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf("10000") }
    var lastService by remember { mutableStateOf("") }
    var plcUrl by remember { mutableStateOf("") }
    var plcToken by remember { mutableStateOf("") }
    val isMachine = kind == Kinds.MACHINE

    Screen(title = "Nuevo activo", onBack = onBack) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionLabel("TIPO")
            ChoiceChips(
                options = Kinds.all.map { it to Kinds.label(it) },
                selected = kind,
                onSelect = { kind = it }
            )
            FgField(brand, { brand = it }, "Marca")
            FgField(model, { model = it }, "Modelo")
            FgField(year, { year = it }, "Año", keyboard = KeyboardType.Number)
            FgField(plate, { plate = it }, if (isMachine) "Serial / código interno" else "Placa")
            if (!isMachine) FgField(vin, { vin = it }, "VIN (opcional)")
            FgField(mileage, { mileage = it }, if (isMachine) "Horas de uso actuales" else "Kilometraje actual", keyboard = KeyboardType.Decimal)
            FgField(interval, { interval = it }, "Intervalo de servicio (km u horas; 0 = sin recordatorio)", keyboard = KeyboardType.Decimal)
            FgField(lastService, { lastService = it }, "Km/horas del último servicio (opcional)", keyboard = KeyboardType.Decimal)
            if (isMachine) {
                SectionLabel("INTEGRACIÓN PLC (opcional)")
                FgField(plcUrl, { plcUrl = it }, "Endpoint HTTP del PLC (ej. http://192.168.1.50/api/data)", keyboard = KeyboardType.Uri)
                FgField(plcToken, { plcToken = it }, "Token Bearer (opcional)", password = true)
            }
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = "Guardar",
                enabled = brand.isNotBlank() && model.isNotBlank()
            ) {
                val km = mileage.toNum()
                vm.addAsset(
                    AssetEntity(
                        kind = kind,
                        brand = brand.trim(),
                        model = model.trim(),
                        year = year.trim().toIntOrNull(),
                        plate = plate.trim(),
                        vin = vin.trim(),
                        mileageKm = km,
                        serviceIntervalKm = interval.toNum(),
                        lastServiceKm = if (lastService.isBlank()) km else lastService.toNum(),
                        plcUrl = plcUrl.trim(),
                        plcToken = plcToken.trim(),
                        createdAt = System.currentTimeMillis()
                    ),
                    onDone = onBack
                )
            }
        }
    }
}
