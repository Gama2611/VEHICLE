package com.fleetguard.app.plc

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Lee un endpoint HTTP(S) de un PLC/gateway que devuelva JSON y lo aplana a pares clave/valor. */
object PlcClient {
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun fetch(url: String, token: String): Result<List<Pair<String, String>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(url.isNotBlank()) { "Configura primero el endpoint del PLC." }
                val builder = Request.Builder().url(url.trim()).get()
                if (token.isNotBlank()) builder.header("Authorization", "Bearer ${token.trim()}")
                http.newCall(builder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code}")
                    val trimmed = body.trim()
                    val out = mutableListOf<Pair<String, String>>()
                    when {
                        trimmed.startsWith("{") -> flatten("", JSONObject(trimmed), out)
                        trimmed.startsWith("[") -> flatten("", JSONArray(trimmed), out)
                        else -> out.add("respuesta" to trimmed.take(500))
                    }
                    out.toList()
                }
            }
        }

    private fun flatten(prefix: String, value: Any?, out: MutableList<Pair<String, String>>) {
        when (value) {
            is JSONObject -> {
                val keys = value.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    flatten(if (prefix.isEmpty()) k else "$prefix.$k", value.opt(k), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    flatten(if (prefix.isEmpty()) "[$i]" else "$prefix[$i]", value.opt(i), out)
                }
            }
            else -> out.add((if (prefix.isEmpty()) "valor" else prefix) to value.toString())
        }
    }
}
