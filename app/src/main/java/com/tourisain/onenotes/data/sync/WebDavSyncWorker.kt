package com.tourisain.onenotes.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.data.security.BackupPasswordPolicy
import com.tourisain.onenotes.data.settings.SettingsRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WebDavSyncWorkerEntryPoint {
    fun settingsRepository(): SettingsRepository
    fun webDavSyncRepository(): WebDavSyncRepository
}

class WebDavSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WebDavSyncWorkerEntryPoint::class.java,
        )
        val settingsRepository = entryPoint.settingsRepository()
        val webDavSyncRepository = entryPoint.webDavSyncRepository()
        val preferences = settingsRepository.preferences.first()
        if (!preferences.webDavAutoSyncEnabled) {
            return Result.success()
        }
        val syncPassword = preferences.webDavSyncPassword
        if (preferences.webDavUrl.isBlank() || syncPassword.isBlank()) {
            return Result.success()
        }
        if (!BackupPasswordPolicy.isStrong(syncPassword)) {
            // A saved but too weak password blocks every sync attempt, so leave a bounded trace of the reason.
            AppCrashLogger.recordCheckpoint(
                applicationContext,
                "webdav-sync skipped: sync password does not meet the backup password policy",
            )
            return Result.success()
        }
        return try {
            webDavSyncRepository.syncNow()
            Result.success()
        } catch (e: Exception) {
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                AppCrashLogger.recordNonFatal(applicationContext, "webdav-sync", e)
                Result.failure()
            }
        }
    }
}