package com.example

import android.app.Application
import com.example.core.configureAppCheck

/**
 * Ensures FirebaseApp and App Check are initialized once at process start,
 * even when background components (WakeWordService, VoiceInteractionService)
 * launch before MainActivity.
 */
class SupramaniApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        configureAppCheck(this, null)
    }
}
