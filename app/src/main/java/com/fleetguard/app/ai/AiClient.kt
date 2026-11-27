package com.fleetguard.app.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ChatMsg(val role: String, val text: String) // role: "user" | "assistant"

enum class AiProvider(
    val id: String,
    val label: String,
    val shortName: String,
    val defaultModel: String,
    val keyHint: String,
    val keyUrl: String
) {
    GEMINI("gemini", "Google Gemini", "Gemini", "gemini-2.0-flash", "AIza...", "https://aistudio.google.com/apikey"),
    OPENAI("openai", "ChatGPT (OpenAI)", "ChatGPT", "gpt-4o-mini", "sk-...", "https://platform.openai.com/api-keys"),
    CLAUDE("claude", "Claude (Anthropic)", "Claude", "claude-sonnet-5-5", "sk-ant-...", "https://console.anthropic.com/settings/keys"),
    DEEPSEEK("deepseek", "DeepSeek", "DeepSeek", "deepseek-chat", "sk-...", "https://platform.deepseek.com/api_keys");

    companion object {
        fun fromId(id: String?): AiProvider = values().firstOrNull { it.id == id } ?: GEMINI
    }
}

/** Cliente unificado para Gemini, ChatGPT, Claude y DeepSeek (usa la clave del propio usuario). */
object AiClient {
    private val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .build()

    private val JSON_TYPE = "application/json; charset=utf-8".toMediaType()

    suspend fun chat(
        provider: AiProvider,
        apiKey: String,
        model: String,
        system: String,
        history: List<ChatMsg>
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(apiKey.isNotBlank()) { "Falta la clave de API de ${provider.label}. Configúrala en Ajustes." }
            val msgs = normalize(history)
            require(msgs.isNotEmpty()) { "No hay mensaje que enviar." }
            val request = buildRequest(provider, apiKey.trim(), model.trim(), system, msgs)
            http.newCall(request).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("${provider.label} (HTTP ${resp.code}): ${errorMessage(raw)}")
                }
                parse(provider, raw)
            }
        }
    }

    /** Une mensajes consecutivos del mismo rol y asegura que empiece por el usuario. */
    private fun normalize(history: List<ChatMsg>): List<ChatMsg> {
        val out = mutableListOf<ChatMsg>()
        for (m in history) {
            if (m.text.isBlank()) continue
            if (out.isNotEmpty() && out.last().role == m.role) {
                out[out.size - 1] = out.last().copy(text = out.last().text + "\n\n" + m.text)
            } else {
                out.add(m)
            }
        }
        return out.dropWhile { it.role != "user" }
    }

    private fun buildRequest(
        provider: AiProvider,
        key: String,
        model: String,
        system: String,
        msgs: List<ChatMsg>
    ): Request {
        return when (provider) {
            AiProvider.GEMINI -> {
                val contents = JSONArray()
                for (m in msgs) {
                    contents.put(
                        JSONObject()
                            .put("role", if (m.role == "user") "user" else "model")
                            .put("parts", JSONArray().put(JSONObject().put("text", m.text)))
                    )
                }
                val body = JSONObject()
                    .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                    .put("contents", contents)
                Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/${model.removePrefix("models/")}:generateContent")
                    .header("x-goog-api-key", key)
                    .post(body.toString().toRequestBody(JSON_TYPE))
                    .build()
            }

            AiProvider.OPENAI, AiProvider.DEEPSEEK -> {
                val arr = JSONArray().put(JSONObject().put("role", "system").put("content", system))
                for (m in msgs) arr.put(JSONObject().put("role", m.role).put("content", m.text))
                val body = JSONObject().put("model", model).put("messages", arr)
                val url = if (provider == AiProvider.OPENAI) {
                    "https://api.openai.com/v1/chat/completions"
                } else {
                    "https://api.deepseek.com/chat/completions"
                }
                Request.Builder()
                    .url(url)
                    .header("Authorization", "Bearer $key")
                    .post(body.toString().toRequestBody(JSON_TYPE))
                    .build()
            }

            AiProvider.CLAUDE -> {
                val arr = JSONArray()
                for (m in msgs) arr.put(JSONObject().put("role", m.role).put("content", m.text))
                val body = JSONObject()
                    .put("model", model)
                    .put("max_tokens", 1500)
                    .put("system", system)
                    .put("messages", arr)
                Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .header("x-api-key", key)
                    .header("anthropic-version", "2023-06-01")
                    .post(body.toString().toRequestBody(JSON_TYPE))
                    .build()
            }
        }
    }

    private fun parse(provider: AiProvider, raw: String): String {
        val json = JSONObject(raw)
        val text: String = when (provider) {
            AiProvider.GEMINI -> {
                val parts = json.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                buildString {
                    if (parts != null) {
                        for (i in 0 until parts.length()) append(parts.optJSONObject(i)?.optString("text").orEmpty())
                    }
                }
            }

            AiProvider.OPENAI, AiProvider.DEEPSEEK ->
                json.optJSONArray("choices")?.optJSONObject(0)
                    ?.optJSONObject("message")?.optString("content").orEmpty()

            AiProvider.CLAUDE -> {
                val arr = json.optJSONArray("content")
                buildString {
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val block = arr.optJSONObject(i)
                            if (block != null && block.optString("type") == "text") append(block.optString("text"))
                        }
                    }
                }
            }
        }
        if (text.isBlank()) {
            throw IllegalStateException("${provider.label} no devolvió texto. Respuesta: ${raw.take(200)}")
        }
        return text.trim()
    }

    private fun errorMessage(raw: String): String {
        return try {
            val err = JSONObject(raw).opt("error")
            when (err) {
                is JSONObject -> err.optString("message", raw.take(300))
                is String -> err
                else -> raw.take(300)
            }
        } catch (e: Exception) {
            raw.take(300)
        }
    }
}
