package com.tourisain.onenotes.data.settings

import android.util.Patterns
import java.util.Locale

object LocalAccountValidator {
    fun normalizeName(name: String): String = name.trim().take(MAX_ACCOUNT_NAME_LENGTH)

    fun normalizeEmail(email: String): String =
        email.trim().lowercase(Locale.US).take(MAX_ACCOUNT_EMAIL_LENGTH)

    fun isValidName(name: String): Boolean {
        val normalized = normalizeName(name)
        return normalized.isNotBlank() && normalized.all { it.isLetter() }
    }

    fun isValidEmail(email: String): Boolean {
        val normalized = normalizeEmail(email)
        return normalized.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(normalized).matches()
    }

    fun isValid(name: String, email: String): Boolean =
        isValidName(name) && isValidEmail(email)
}

private const val MAX_ACCOUNT_NAME_LENGTH = 96
private const val MAX_ACCOUNT_EMAIL_LENGTH = 96
