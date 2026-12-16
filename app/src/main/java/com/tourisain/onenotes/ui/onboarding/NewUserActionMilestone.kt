package com.tourisain.onenotes.ui.onboarding

import android.content.Context
import com.tourisain.onenotes.ui.i18n.Strings

enum class NewUserActionMilestone {
    QuickDraftCreated,
    NoteCreated,
    FirstInkStroke,
    TextConverted,
    ShareImageCreated,
}

data class NewUserActionFeedback(
    val id: String,
    val milestone: NewUserActionMilestone,
    val title: String,
    val message: String,
)

object NewUserActionFeedbackStore {
    fun buildIfEligible(
        context: Context,
        onboardingCompletedAt: Long,
        milestone: NewUserActionMilestone,
        strings: Strings,
    ): NewUserActionFeedback? {
        val now = System.currentTimeMillis()
        if (onboardingCompletedAt <= 0L || now - onboardingCompletedAt !in 0L..NEW_USER_FEEDBACK_WINDOW_MS) {
            return null
        }
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val shown = prefs.getStringSet(KEY_SHOWN_MILESTONES, emptySet()).orEmpty()
        val key = milestone.name
        if (key in shown) return null
        prefs.edit()
            .putStringSet(KEY_SHOWN_MILESTONES, shown + key)
            .apply()
        return milestone.toFeedback(strings)
    }

    private fun NewUserActionMilestone.toFeedback(strings: Strings): NewUserActionFeedback =
        when (this) {
            NewUserActionMilestone.QuickDraftCreated -> NewUserActionFeedback(
                id = name,
                milestone = this,
                title = strings.newUserFeedbackDraftTitle,
                message = strings.newUserFeedbackDraftMessage,
            )
            NewUserActionMilestone.NoteCreated -> NewUserActionFeedback(
                id = name,
                milestone = this,
                title = strings.newUserFeedbackNoteTitle,
                message = strings.newUserFeedbackNoteMessage,
            )
            NewUserActionMilestone.FirstInkStroke -> NewUserActionFeedback(
                id = name,
                milestone = this,
                title = strings.newUserFeedbackInkTitle,
                message = strings.newUserFeedbackInkMessage,
            )
            NewUserActionMilestone.TextConverted -> NewUserActionFeedback(
                id = name,
                milestone = this,
                title = strings.newUserFeedbackConvertTitle,
                message = strings.newUserFeedbackConvertMessage,
            )
            NewUserActionMilestone.ShareImageCreated -> NewUserActionFeedback(
                id = name,
                milestone = this,
                title = strings.newUserFeedbackShareTitle,
                message = strings.newUserFeedbackShareMessage,
            )
        }
}

private const val PREFS_NAME = "new_user_action_feedback"
private const val KEY_SHOWN_MILESTONES = "shown_milestones"
private const val NEW_USER_FEEDBACK_WINDOW_MS = 14L * 24L * 60L * 60L * 1000L
