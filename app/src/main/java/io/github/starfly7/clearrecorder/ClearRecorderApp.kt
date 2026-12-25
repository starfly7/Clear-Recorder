package io.github.starfly7.clearrecorder

import android.app.Application

/**
 * App entry point. Its one job at startup is installing the crash
 * logger before any screen, service, or widget code can fail, so a
 * crash anywhere in the process leaves a readable log file behind.
 */
class ClearRecorderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashLogger.install(this)
    }
}
