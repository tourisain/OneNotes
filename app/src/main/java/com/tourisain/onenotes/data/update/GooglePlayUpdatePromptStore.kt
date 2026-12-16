package com.tourisain.onenotes.data.update

import android.content.Context

object GooglePlayUpdatePromptStore {
    private const val PREFS_NAME = "google_play_update_prompt"
    private const val KEY_SNOOZED_VERSION_CODE = "snoozed_version_code"
    private const val KEY_SNOOZED_AT = "snoozed_at"
    private const val SNOOZE_MS = 24L * 60L * 60L * 1000L

    fun shouldPrompt(context: Context, availableVersionCode: Int, now: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val snoozedVersionCode = prefs.getInt(KEY_SNOOZED_VERSION_CODE, 0)
        val snoozedAt = prefs.getLong(KEY_SNOOZED_AT, 0L)
        if (snoozedVersionCode != availableVersionCode) return true
        return now - snoozedAt >= SNOOZE_MS
    }

    fun snooze(context: Context, availableVersionCode: Int, now: Long = System.currentTimeMillis()) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_SNOOZED_VERSION_CODE, availableVersionCode)
            .putLong(KEY_SNOOZED_AT, now)
            .apply()
    }
}
