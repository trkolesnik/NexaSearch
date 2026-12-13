package com.example.manager

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypts and decrypts saved credentials locally using Android Keystore AES-256-GCM
 * with an app-private randomized fallback key when Keystore hardware is unavailable (e.g. JVM tests).
 */
class PasswordCryptoHelper(private val context: Context) {

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$PREFIX_V1:$ivB64:$cipherB64"
    }

    fun decrypt(payload: String): String? {
        if (payload.isBlank()) return ""
        return runCatching {
            if (!payload.startsWith("$PREFIX_V1:")) return@runCatching null
            val parts = payload.split(':')
            if (parts.size != 3) return@runCatching null
            val iv = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
            val key = getOrCreateSecretKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        return runCatching { getOrCreateKeystoreKey() }.getOrElse { getOrCreateFallbackKey() }
    }

    private fun getOrCreateKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = (ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun getOrCreateFallbackKey(): SecretKey {
        val prefs = context.getSharedPreferences(FALLBACK_PREFS, Context.MODE_PRIVATE)
        val encoded = prefs.getString(FALLBACK_KEY_PREF, null)
        val raw = if (!encoded.isNullOrBlank()) {
            Base64.decode(encoded, Base64.NO_WRAP)
        } else {
            ByteArray(32).also { bytes ->
                SecureRandom().nextBytes(bytes)
                prefs.edit().putString(FALLBACK_KEY_PREF, Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
            }
        }
        return SecretKeySpec(raw, "AES")
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "nexasearch_pwd_master_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        private const val PREFIX_V1 = "v1"
        private const val FALLBACK_PREFS = "nexa_crypto_fallback"
        private const val FALLBACK_KEY_PREF = "aes_key_b64"
    }
}
