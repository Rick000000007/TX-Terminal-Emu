package com.example.terminal

import android.content.Context
import java.io.File
import java.lang.Thread.UncaughtExceptionHandler

class CrashHandler(private val context: Context) : UncaughtExceptionHandler {
    private val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()

    override fun uncaughtException(t: Thread, e: Throwable) {
        try {
            val internalDir = File(context.filesDir, "internal")
            DiagnosticsManager.logCrash(t, e, internalDir, null)
        } catch (ex: Exception) {
            // Ignore
        } finally {
            defaultHandler?.uncaughtException(t, e)
        }
    }
}
