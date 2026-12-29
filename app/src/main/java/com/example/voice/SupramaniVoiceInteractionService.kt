package com.example.voice

import android.service.voice.VoiceInteractionService
import android.util.Log

/**
 * Declares Hey Supramani as an optional system default digital assistant.
 *
 * NOTE ON ANDROID PLATFORM LIMITS:
 * Third-party apps can implement VoiceInteractionService so users can pick them
 * under Settings > Default apps > Digital assistant app. Hardware always-on DSP
 * hotword detection (AlwaysOnHotwordDetector) requires privileged OEM/system
 * signature permissions and cannot be enabled by normal apps.
 */
class SupramaniVoiceInteractionService : VoiceInteractionService() {

    override fun onReady() {
        super.onReady()
        Log.d(TAG, "Hey Supramani VoiceInteractionService ready.")
    }

    override fun onShutdown() {
        Log.d(TAG, "Hey Supramani VoiceInteractionService shutting down.")
        super.onShutdown()
    }

    companion object {
        private const val TAG = "SupramaniVoiceInteract"
    }
}
