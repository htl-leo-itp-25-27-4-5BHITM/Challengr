package com.challengrapp.challengr.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.core.content.edit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Tokens verschlüsselt speichern („angemeldet bleiben“ wie iOS `TokenStore` im Schlüsselbund):
 * AES-GCM mit einem Schlüssel im Android Keystore, der das Gerät nie verlässt.
 */
class TokenStore(context: Context) {
    private val prefs = context.getSharedPreferences("tokens", Context.MODE_PRIVATE)

    /** Streikt der Keystore (kommt auf manchen Handys vor), einmal mit neuem Schlüssel; sonst bleibt man nur bis zum Schließen angemeldet. */
    fun save(key: String, value: String) {
        try {
            encrypt(key, value)
        } catch (_: Exception) {
            try {
                KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)
                encrypt(key, value)
            } catch (e: Exception) {
                Log.w("TokenStore", "Login lässt sich nicht speichern", e)
            }
        }
    }

    private fun encrypt(key: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val data = cipher.iv + cipher.doFinal(value.toByteArray())
        prefs.edit { putString(key, Base64.encodeToString(data, Base64.NO_WRAP)) }
    }

    fun load(key: String): String? {
        val data = prefs.getString(key, null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, data, 0, IV_SIZE))
            String(cipher.doFinal(data, IV_SIZE, data.size - IV_SIZE))
        } catch (e: Exception) {
            // Schlüssel weg (z. B. nach Backup-Wiederherstellung) → neu anmelden
            prefs.edit { remove(key) }
            null
        }
    }

    fun clear() = prefs.edit { clear() }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        const val REFRESH_TOKEN = "refreshToken"
        const val ID_TOKEN = "idToken"
        private const val ALIAS = "challengr-tokens"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12
    }
}
