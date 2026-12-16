package com.tourisain.onenotes

import android.app.Application
import com.tourisain.onenotes.data.logging.AppCrashLogger
import com.tourisain.onenotes.ui.components.SampledImageMemory
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class NotesApplication : Application() {
    override fun onCreate() {
        AppCrashLogger.install(this)
        super.onCreate()
        AppCrashLogger.recordCheckpoint(this, "Application.onCreate complete")
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        SampledImageMemory.trim(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW_LEVEL) {
            RuntimeCacheCleaner.trimRegenerableDiskCaches(this, aggressive = false)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        SampledImageMemory.clear()
        RuntimeCacheCleaner.trimRegenerableDiskCaches(this, aggressive = true)
    }
}

private const val TRIM_MEMORY_RUNNING_LOW_LEVEL = 10
