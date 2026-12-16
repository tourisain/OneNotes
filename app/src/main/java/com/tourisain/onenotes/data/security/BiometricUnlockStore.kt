package com.tourisain.onenotes.data.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BiometricUnlockStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("biometric_unlock", Context.MODE_PRIVATE)

    private val keyStore: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun getOrCreateKey(): SecretKey {
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    fun getCipherForEncrypt(): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        return cipher
    }

    fun getCipherForDecrypt(iv: ByteArray): Cipher {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
        return cipher
    }

    fun saveEncryptedPassword(noteId: String, cipher: Cipher, password: String): Boolean {
        return try {
            val encrypted = cipher.doFinal(password.toByteArray(Charsets.UTF_8))
            val iv = cipher.iv
            val combined = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString(noteId, combined).apply()
            true
        } catch (e: Exception) {
            false
        }
    }

    fun decryptPassword(noteId: String, cipher: Cipher): String? {
        val combined = prefs.getString(noteId, null) ?: return null
        val parts = combined.split(":")
        if (parts.size != 2) return null
        return try {
            val decrypted = cipher.doFinal(Base64.decode(parts[1], Base64.NO_WRAP))
            String(decrypted, Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    fun getIv(noteId: String): ByteArray? {
        val combined = prefs.getString(noteId, null) ?: return null
        val parts = combined.split(":")
        if (parts.size != 2) return null
        return Base64.decode(parts[0], Base64.NO_WRAP)
    }

    fun hasEncryptedPassword(noteId: String): Boolean = prefs.contains(noteId)

    fun removeEncryptedPassword(noteId: String) {
        prefs.edit().remove(noteId).apply()
    }

    fun removeKey() {
        try { keyStore.deleteEntry(KEY_ALIAS) } catch (_: Exception) {}
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_ALIAS = "onenotes_biometric_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}