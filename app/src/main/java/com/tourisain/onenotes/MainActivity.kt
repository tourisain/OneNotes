package com.tourisain.onenotes

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.ui.OneNotesApp
import com.tourisain.onenotes.ui.components.SampledImageMemory
import com.tourisain.onenotes.ui.feedback.PLAY_STORE_REVIEW_URL
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private lateinit var appUpdateManager: AppUpdateManager
    private val googlePlayUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            AppCrashLogger.recordAction(this, "google_play_update.flow_result:${result.resultCode}")
        }
    }
    private val googlePlayUpdateInstallStateListener = InstallStateUpdatedListener { state ->
        if (state.installStatus() == InstallStatus.DOWNLOADED && ::appUpdateManager.isInitialized) {
            AppCrashLogger.recordAction(this, "google_play_update.downloaded")
            runCatching { appUpdateManager.completeUpdate() }
                .onFailure { throwable -> AppCrashLogger.recordNonFatal(this, "google-play-update-complete", throwable) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        AppCrashLogger.recordCheckpoint(this, "MainActivity.onCreate before super")
        super.onCreate(savedInstanceState)
        AppCrashLogger.recordCheckpoint(this, "MainActivity.onCreate after super")
        appUpdateManager = AppUpdateManagerFactory.create(this)
        runCatching { appUpdateManager.registerListener(googlePlayUpdateInstallStateListener) }
        AppCrashLogger.recordCheckpoint(this, "MainActivity.setContent before")
        setContent {
            OneNotesApp(onExit = ::finish)
        }
    }

    override fun onResume() {
        super.onResume()
        resumeGooglePlayUpdateIfNeeded()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    override fun onDestroy() {
        if (::appUpdateManager.isInitialized) {
            runCatching { appUpdateManager.unregisterListener(googlePlayUpdateInstallStateListener) }
        }
        super.onDestroy()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        SampledImageMemory.trim(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW_LEVEL) {
            RuntimeCacheCleaner.trimRegenerableDiskCaches(this, aggressive = false)
            AppCrashLogger.recordAction(this, "memory.trim:$level")
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        SampledImageMemory.clear()
        RuntimeCacheCleaner.trimRegenerableDiskCaches(this, aggressive = true)
        AppCrashLogger.recordAction(this, "memory.low_clear_caches")
    }

    companion object {
        const val EXTRA_OPEN_NOTE_ID = "com.tourisain.onenotes.extra.OPEN_NOTE_ID"
    }

    fun checkGooglePlayUpdate(
        onAvailable: (GooglePlayUpdatePrompt) -> Unit,
        onFailure: (Throwable) -> Unit,
    ) {
        if (!::appUpdateManager.isInitialized) return
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                info.toGooglePlayUpdatePromptOrNull()?.let(onAvailable)
            }
            .addOnFailureListener(onFailure)
    }

    fun startGooglePlayUpdate(prompt: GooglePlayUpdatePrompt): Boolean =
        runCatching {
            appUpdateManager.startUpdateFlowForResult(
                prompt.appUpdateInfo,
                googlePlayUpdateLauncher,
                AppUpdateOptions.newBuilder(prompt.updateType).build(),
            )
        }.getOrDefault(false)

    private fun resumeGooglePlayUpdateIfNeeded() {
        if (!::appUpdateManager.isInitialized) return
        appUpdateManager.appUpdateInfo
            .addOnSuccessListener { info ->
                when {
                    info.updateAvailability() == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
                        info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> {
                        startGooglePlayUpdate(GooglePlayUpdatePrompt(info, AppUpdateType.IMMEDIATE))
                    }
                    info.installStatus() == InstallStatus.DOWNLOADED -> {
                        runCatching { appUpdateManager.completeUpdate() }
                            .onFailure { throwable -> AppCrashLogger.recordNonFatal(this, "google-play-update-resume-complete", throwable) }
                    }
                }
            }
            .addOnFailureListener { throwable -> AppCrashLogger.recordNonFatal(this, "google-play-update-resume", throwable) }
    }
}

data class GooglePlayUpdatePrompt(
    val appUpdateInfo: AppUpdateInfo,
    val updateType: Int,
) {
    val availableVersionCode: Int get() = appUpdateInfo.availableVersionCode()
}

private fun AppUpdateInfo.toGooglePlayUpdatePromptOrNull(): GooglePlayUpdatePrompt? {
    val availability = updateAvailability()
    if (availability == UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS &&
        isUpdateTypeAllowed(AppUpdateType.IMMEDIATE)
    ) {
        return GooglePlayUpdatePrompt(this, AppUpdateType.IMMEDIATE)
    }
    if (availability != UpdateAvailability.UPDATE_AVAILABLE) return null
    val updateType = when {
        isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
        isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
        else -> return null
    }
    return GooglePlayUpdatePrompt(this, updateType)
}

internal tailrec fun Context.findActivity(): Activity? =
    when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

internal fun openGooglePlayStorePage(context: Context): Boolean =
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_REVIEW_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

private const val TRIM_MEMORY_RUNNING_LOW_LEVEL = 10
