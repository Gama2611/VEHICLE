package com.fleetguard.app.util

import com.fleetguard.app.data.AssetEntity
import com.fleetguard.app.data.FuelLogEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object Kinds {
    const val MACHINE = "MAQUINA"
    val vehicleKinds = listOf("CARRO", "MOTO", "CAMION", "GANDOLA")
    val all = vehicleKinds + MACHINE

    fun label(kind: String): String = when (kind) {
        "CARRO" -> "Carro"
        "MOTO" -> "Moto"
        "CAMION" -> "Camión"
        "GANDOLA" -> "Gandola"
        MACHINE -> "Máquina"
        else -> kind
    }
}

object Severity {
    const val INFO = "INFO"
    const val ADVERTENCIA = "ADVERTENCIA"
    const val CRITICO = "CRITICO"
    val all = listOf(INFO, ADVERTENCIA, CRITICO)

    fun label(s: String): String = when (s) {
        INFO -> "Informativo"
        ADVERTENCIA -> "Advertencia"
        CRITICO -> "Crítico"
        else -> s
    }
}

fun AssetEntity.isMachine(): Boolean = kind == Kinds.MACHINE

fun String.toNum(): Double = replace(',', '.').trim().toDoubleOrNull() ?: 0.0

fun formatDate(ts: Long): String = SimpleDateFormat("dd MMM yyyy", Locale("es")).format(Date(ts))

fun formatDateTime(ts: Long): String = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("es")).format(Date(ts))

fun Double.km(): String = String.format(Locale.US, "%,.0f", this)

fun Double.dec(decimals: Int = 1): String = String.format(Locale.US, "%.${decimals}f", this)

fun money(v: Double): String = "$" + String.format(Locale.US, "%,.2f", v)

fun startOfMonth(): Long {
    val c = Calendar.getInstance()
    c.set(Calendar.DAY_OF_MONTH, 1)
    c.set(Calendar.HOUR_OF_DAY, 0)
    c.set(Calendar.MINUTE, 0)
    c.set(Calendar.SECOND, 0)
    c.set(Calendar.MILLISECOND, 0)
    return c.timeInMillis
}

/** Km (u horas) restantes para el próximo servicio; negativo = vencido; null = sin intervalo. */
fun serviceRemainingKm(a: AssetEntity): Double? =
    if (a.serviceIntervalKm > 0) a.serviceIntervalKm - (a.mileageKm - a.lastServiceKm) else null

data class FuelStats(val kmPerLiter: Double?, val totalSpent: Double, val costPerKm: Double?)

fun fuelStats(logs: List<FuelLogEntity>): FuelStats {
    val total = logs.sumOf { it.liters * it.pricePerLiter }
    val asc = logs.filter { it.mileageKm > 0 }.sortedBy { it.mileageKm }
    if (asc.size < 2) return FuelStats(null, total, null)
    val km = asc.last().mileageKm - asc.first().mileageKm
    val liters = asc.drop(1).sumOf { it.liters }
    val cost = asc.drop(1).sumOf { it.liters * it.pricePerLiter }
    val kpl = if (liters > 0 && km > 0) km / liters else null
    val cpk = if (km > 0) cost / km else null
    return FuelStats(kpl, total, cpk)
}
