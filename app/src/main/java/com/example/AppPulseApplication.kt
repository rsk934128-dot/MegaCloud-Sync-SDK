package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import java.io.File

class AppPulseApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        ensureFirebaseInitialized()
        installCrashRecorder()
    }

    private fun ensureFirebaseInitialized() {
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                val app = FirebaseApp.initializeApp(this)
                if (app == null) {
                    Log.w(TAG, "FirebaseApp.initializeApp returned null; Firebase features may be limited.")
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Firebase initialization failed safely during Application startup", t)
        }
    }

    private fun installCrashRecorder() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val crashFile = File(filesDir, "last_startup_crash.log")
                crashFile.writeText(
                    "Thread: ${thread.name}\n${Log.getStackTraceString(throwable)}"
                )
            } catch (_: Throwable) {
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    companion object {
        private const val TAG = "AppPulseApp"
    }
}
