package com.fleetguard.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.fleetguard.app.ai.AiProvider

/** Guarda claves de API y modelo elegido con cifrado AES-256 (Android Keystore). */
class SecureSettings(private val context: Context) {

    private val prefs: SharedPreferences = create()

    private fun create(): SharedPreferences {
        fun build(): SharedPreferences {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            return EncryptedSharedPreferences.create(
                context,
                FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
        return try {
            build()
        } catch (e: Exception) {
            context.deleteSharedPreferences(FILE)
            build()
        }
    }

    fun apiKey(p: AiProvider): String = prefs.getString("key_${p.id}", "") ?: ""

    fun setApiKey(p: AiProvider, value: String) {
        prefs.edit().putString("key_${p.id}", value).apply()
    }

    fun model(p: AiProvider): String =
        prefs.getString("model_${p.id}", null)?.takeIf { it.isNotBlank() } ?: p.defaultModel

    fun setModel(p: AiProvider, value: String) {
        prefs.edit().putString("model_${p.id}", value).apply()
    }

    var activeProvider: AiProvider
        get() = AiProvider.fromId(prefs.getString("active_provider", null))
        set(value) {
            prefs.edit().putString("active_provider", value.id).apply()
        }

    private companion object {
        const val FILE = "fleetguard_secure_prefs"
    }
}
