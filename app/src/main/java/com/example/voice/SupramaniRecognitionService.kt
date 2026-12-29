package com.example.voice

import android.content.Intent
import android.speech.RecognitionService
import android.speech.SpeechRecognizer

/**
 * Companion RecognitionService declared alongside VoiceInteractionService
 * as required by Android's default assistant metadata contract.
 */
class SupramaniRecognitionService : RecognitionService() {

    override fun onStartListening(recognizerIntent: Intent?, listener: Callback?) {
        // Hey Supramani performs speech capture via Android's on-device/system SpeechRecognizer
        // inside WakeWordService to avoid circular binding.
        listener?.error(SpeechRecognizer.ERROR_CLIENT)
    }

    override fun onCancel(listener: Callback?) = Unit

    override fun onStopListening(listener: Callback?) = Unit
}
