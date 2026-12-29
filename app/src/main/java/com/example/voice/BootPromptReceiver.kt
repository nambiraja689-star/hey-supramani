package com.example.voice

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.core.PreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/**
 * After device reboot, NEVER starts the microphone silently.
 * If the user had Background Assistant enabled, posts a transparent
 * tap-to-resume notification so listening restarts only on explicit user action.
 */
class BootPromptReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        Thread {
            try {
                val enabled = runBlocking {
                    PreferencesRepository(context.applicationContext)
                        .preferencesFlow
                        .first()
                        .backgroundAssistantEnabled
                }
                if (enabled) {
                    WakeWordService.postRebootResumeNotification(context.applicationContext)
                }
            } catch (_: Exception) {
                // Fail safely without starting any background mic service.
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
