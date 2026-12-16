package com.tourisain.onenotes.data.security

import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ContentCrypto @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val appContext = context.applicationContext
    private val keyAlias = "${KEY_ALIAS_PREFIX}.${context.applicationContext.packageName}"
    private val secureRandom = SecureRandom()

    fun encrypt(plainText: String): String {
        if (plainText.isEncryptedValue()) return plainText
        return runCatching {
            encryptWithKey(plainText, secretKey(), KEYSTORE_PREFIX)
        }.getOrElse {
            encryptWithKey(plainText, fallbackSecretKey(), FALLBACK_PREFIX)
        }
    }

    fun decrypt(value: String): String = decryptOrNull(value).orEmpty()

    /**
     * Decrypts [value] and keeps a failed decryption distinguishable from empty content:
     * null when the ciphertext could not be decrypted, the plaintext otherwise (an empty string for an empty note).
     */
    fun decryptOrNull(value: String): String? =
        decryptOutcomeOrNull(value, value.isEncryptedValue()) { decryptPayload(it) }

    private fun decryptPayload(value: String): String {
        val prefix = value.encryptionPrefix()
        val key = if (prefix == FALLBACK_PREFIX) fallbackSecretKey() else secretKey()
        val payload = Base64.decode(value.removePrefix(prefix), Base64.NO_WRAP)
        require(payload.size > IV_SIZE_BYTES) { "Encrypted value is too short." }
        val iv = payload.copyOfRange(0, IV_SIZE_BYTES)
        val encrypted = payload.copyOfRange(IV_SIZE_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    fun isEncrypted(value: String): Boolean = value.isEncryptedValue()

    private fun encryptWithKey(plainText: String, key: SecretKey, prefix: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val iv = ByteArray(IV_SIZE_BYTES).also { secureRandom.nextBytes(it) }
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_SIZE_BITS, iv))
        val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        return "$prefix${Base64.encodeToString(iv + encrypted, Base64.NO_WRAP)}"
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        runCatching {
            (keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey
        }.getOrNull()?.let { return it }

        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    private fun fallbackSecretKey(): SecretKey {
        val preferences = appContext.getSharedPreferences(FALLBACK_PREFS_NAME, MODE_PRIVATE)
        val existingKey = preferences.getString(FALLBACK_KEY_NAME, null)
            ?.let { encoded -> runCatching { Base64.decode(encoded, Base64.NO_WRAP) }.getOrNull() }
            ?.takeIf { it.size == FALLBACK_KEY_BYTES }
        val keyBytes = existingKey ?: ByteArray(FALLBACK_KEY_BYTES).also { bytes ->
            secureRandom.nextBytes(bytes)
            preferences.edit()
                .putString(FALLBACK_KEY_NAME, Base64.encodeToString(bytes, Base64.NO_WRAP))
                .apply()
        }
        return SecretKeySpec(keyBytes, KeyProperties.KEY_ALGORITHM_AES)
    }

    private fun String.isEncryptedValue(): Boolean = encryptionPrefix().isNotEmpty()

    private fun String.encryptionPrefix(): String =
        when {
            startsWith(KEYSTORE_PREFIX) -> KEYSTORE_PREFIX
            startsWith(FALLBACK_PREFIX) -> FALLBACK_PREFIX
            else -> ""
        }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS_PREFIX = "onenotes_content_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE_BYTES = 12
        private const val TAG_SIZE_BITS = 128
        private const val KEYSTORE_PREFIX = "enc:v1:"
        private const val FALLBACK_PREFIX = "enc:v2:"
        private const val FALLBACK_PREFS_NAME = "onenotes_content_crypto"
        private const val FALLBACK_KEY_NAME = "aes_fallback_key"
        private const val FALLBACK_KEY_BYTES = 32
    }
}

/**
 * Pure decryption contract, free of Android APIs so it stays unit testable: an unencrypted value passes through
 * unchanged, a failed decryption yields null, and a successful one yields its plaintext even when that
 * plaintext is empty.
 */
internal fun decryptOutcomeOrNull(value: String, isEncrypted: Boolean, decrypt: (String) -> String): String? =
    if (!isEncrypted) value else runCatching { decrypt(value) }.getOrNull()
