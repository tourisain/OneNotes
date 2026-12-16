package com.tourisain.onenotes.data.security

object BackupPasswordPolicy {
    fun isStrong(password: String): Boolean =
        password.length >= MIN_LENGTH &&
            password.any { it.isLowerCase() } &&
            password.any { it.isUpperCase() } &&
            password.any { it.isDigit() } &&
            password.any { !it.isLetterOrDigit() }

    const val MIN_LENGTH = 10
}
