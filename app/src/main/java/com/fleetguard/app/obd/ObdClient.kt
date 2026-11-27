package com.fleetguard.app.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

@SuppressLint("MissingPermission")
fun BluetoothDevice.label(): String = try {
    name ?: address
} catch (e: SecurityException) {
    address
}

/** PIDs estándar SAE J1979 (modo 01) con sus fórmulas oficiales. */
enum class Pid(
    val code: String,
    val label: String,
    val unit: String,
    val bytes: Int,
    val calc: (List<Int>) -> Double
) {
    RPM("0C", "RPM", "rpm", 2, { (it[0] * 256 + it[1]) / 4.0 }),
    SPEED("0D", "Velocidad", "km/h", 1, { it[0].toDouble() }),
    COOLANT("05", "Temp. refrigerante", "°C", 1, { it[0] - 40.0 }),
    LOAD("04", "Carga del motor", "%", 1, { it[0] * 100.0 / 255.0 }),
    THROTTLE("11", "Acelerador", "%", 1, { it[0] * 100.0 / 255.0 }),
    INTAKE("0F", "Temp. admisión", "°C", 1, { it[0] - 40.0 }),
    FUEL("2F", "Nivel de combustible", "%", 1, { it[0] * 100.0 / 255.0 }),
    VOLTAGE("42", "Voltaje del módulo", "V", 2, { (it[0] * 256 + it[1]) / 1000.0 });

    val cmd: String get() = "01$code"
}

/**
 * Cliente ELM327 por Bluetooth clásico (SPP). El adaptador debe estar emparejado
 * previamente desde los ajustes de Android (PIN habitual: 1234 o 0000).
 */
class ObdClient {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @SuppressLint("MissingPermission")
    suspend fun connect(device: BluetoothDevice): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            close()
            var s: BluetoothSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
            try {
                s.connect()
            } catch (e: IOException) {
                runCatching { s.close() }
                // Respaldo para clones ELM327 que no anuncian el servicio SPP
                s = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                    .invoke(device, 1) as BluetoothSocket
                s.connect()
            }
            socket = s
            input = s.inputStream
            output = s.outputStream

            for (cmd in listOf("ATZ", "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0")) {
                query(cmd, 3000)
            }
            val probe = query("0100", 9000)
            check(!probe.contains("UNABLE", ignoreCase = true) && !probe.contains("ERROR", ignoreCase = true)) {
                "El adaptador conectó pero no hay comunicación con el vehículo. Pon la llave en ON o enciende el motor."
            }
            Unit
        }.onFailure { close() }
    }

    suspend fun readDtcs(): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = query("03", 7000)
            if (raw.contains("NO DATA", ignoreCase = true)) emptyList<String>() else parseDtcs(raw)
        }
    }

    suspend fun clearDtcs(): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = query("04", 5000)
            hexGroups(raw).any { it.contains("44") }
        }
    }

    /** Devuelve null si el vehículo no soporta el PID (NO DATA). */
    suspend fun readPid(pid: Pid): Result<Double?> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = query(pid.cmd, 3000)
            var value: Double? = null
            for (g in hexGroups(raw)) {
                val i = g.indices.firstOrNull { it + 1 < g.size && g[it] == "41" && g[it + 1].equals(pid.code, ignoreCase = true) }
                    ?: continue
                val data = g.drop(i + 2).map { it.toInt(16) }
                if (data.size >= pid.bytes) {
                    value = pid.calc(data)
                    break
                }
            }
            value
        }
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    @Synchronized
    private fun query(cmd: String, timeoutMs: Long): String {
        val out = output ?: throw IOException("Sin conexión con el adaptador")
        val inp = input ?: throw IOException("Sin conexión con el adaptador")
        while (inp.available() > 0) inp.read()
        out.write((cmd + "\r").toByteArray())
        out.flush()
        val sb = StringBuilder()
        val start = System.currentTimeMillis()
        while (System.currentTimeMillis() - start < timeoutMs) {
            if (inp.available() > 0) {
                val c = inp.read()
                if (c < 0) break
                val ch = c.toChar()
                if (ch == '>') break
                sb.append(ch)
            } else {
                Thread.sleep(20)
            }
        }
        return sb.toString().replace('\r', '\n').trim()
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private val HEX2 = Regex("^[0-9A-Fa-f]{2}$")
        private val INDEX = Regex("^[0-9A-Fa-f]:$")

        /** Agrupa los bytes hex de cada respuesta (soporta multi-trama CAN "0:", "1:"...). */
        internal fun hexGroups(raw: String): List<List<String>> {
            val groups = mutableListOf<MutableList<String>>()
            for (line in raw.split('\n')) {
                val t = line.trim()
                if (t.isEmpty()) continue
                val tokens = t.split(Regex("\\s+"))
                val hex = tokens.filter { HEX2.matches(it) }
                if (hex.isEmpty()) continue
                val idx = tokens.first().takeIf { INDEX.matches(it) }
                if (idx != null && idx != "0:" && groups.isNotEmpty()) {
                    groups.last().addAll(hex)
                } else {
                    groups.add(hex.toMutableList())
                }
            }
            return groups
        }

        /** Modo 03: "43 [n] AA BB ..." -> códigos tipo P0301. */
        internal fun parseDtcs(raw: String): List<String> {
            val codes = linkedSetOf<String>()
            for (g in hexGroups(raw)) {
                val start = g.indexOf("43")
                if (start < 0) continue
                var data = g.drop(start + 1)
                if (data.size % 2 == 1) data = data.drop(1) // CAN: primer byte = cantidad de DTC
                for (pair in data.chunked(2)) {
                    if (pair.size < 2) continue
                    val a = pair[0].toInt(16)
                    val b = pair[1].toInt(16)
                    if (a == 0 && b == 0) continue
                    codes.add(dtcString(a, b))
                }
            }
            return codes.toList()
        }

        private fun dtcString(a: Int, b: Int): String {
            val letter = "PCBU"[(a shr 6) and 3]
            val d1 = (a shr 4) and 3
            val d2 = a and 0xF
            return String.format("%c%d%X%02X", letter, d1, d2, b)
        }
    }
}

object DtcCatalog {
    private val known = mapOf(
        "P0101" to "Sensor MAF (flujo de aire): rango/rendimiento",
        "P0113" to "Sensor temp. aire de admisión: señal alta",
        "P0117" to "Sensor temp. refrigerante: señal baja",
        "P0118" to "Sensor temp. refrigerante: señal alta",
        "P0125" to "Temperatura insuficiente del refrigerante para lazo cerrado",
        "P0128" to "Termostato: refrigerante por debajo de la temperatura regulada",
        "P0130" to "Sensor O2 banco 1 sensor 1: circuito",
        "P0171" to "Mezcla pobre (banco 1)",
        "P0172" to "Mezcla rica (banco 1)",
        "P0174" to "Mezcla pobre (banco 2)",
        "P0175" to "Mezcla rica (banco 2)",
        "P0300" to "Fallo de encendido aleatorio / múltiples cilindros",
        "P0301" to "Fallo de encendido en cilindro 1",
        "P0302" to "Fallo de encendido en cilindro 2",
        "P0303" to "Fallo de encendido en cilindro 3",
        "P0304" to "Fallo de encendido en cilindro 4",
        "P0305" to "Fallo de encendido en cilindro 5",
        "P0306" to "Fallo de encendido en cilindro 6",
        "P0335" to "Sensor de posición del cigüeñal: circuito",
        "P0340" to "Sensor de posición del árbol de levas: circuito",
        "P0401" to "EGR: flujo insuficiente",
        "P0420" to "Eficiencia del catalizador bajo el umbral (banco 1)",
        "P0430" to "Eficiencia del catalizador bajo el umbral (banco 2)",
        "P0442" to "Fuga pequeña en el sistema EVAP",
        "P0455" to "Fuga grande en el sistema EVAP (revisa el tapón de combustible)",
        "P0500" to "Sensor de velocidad del vehículo",
        "P0505" to "Sistema de control de ralentí",
        "P0562" to "Voltaje del sistema bajo",
        "P0563" to "Voltaje del sistema alto",
        "P0600" to "Enlace de comunicación serial",
        "P0700" to "Sistema de control de transmisión",
        "P0715" to "Sensor de velocidad de entrada/turbina",
        "U0100" to "Comunicación perdida con el módulo del motor (ECM/PCM)"
    )

    fun describe(code: String): String = known[code] ?: when (code.firstOrNull()) {
        'P' -> if (code.getOrNull(1) == '0') "Código genérico de tren motriz (SAE)" else "Código específico del fabricante (tren motriz)"
        'C' -> "Chasis (frenos, ABS, suspensión)"
        'B' -> "Carrocería (airbags, confort)"
        'U' -> "Red de comunicación entre módulos"
        else -> "Código desconocido"
    }
}
