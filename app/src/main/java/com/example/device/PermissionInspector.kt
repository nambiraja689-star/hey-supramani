package com.example.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.text.TextUtils
import androidx.core.content.ContextCompat
import com.example.core.PermissionSnapshot

object PermissionInspector {

    fun inspect(context: Context): PermissionSnapshot {
        val mic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED

        val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val contacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val batteryUnrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

        val accessibility = isAccessibilityServiceEnabled(context)
        val speechAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val onDeviceAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
        } else {
            false
        }
        val isDefaultAssistant = isSelectedDefaultAssistant(context)

        return PermissionSnapshot(
            microphoneGranted = mic,
            notificationsGranted = notif,
            contactsGranted = contacts,
            accessibilityEnabled = accessibility,
            batteryUnrestricted = batteryUnrestricted,
            speechRecognitionAvailable = speechAvailable,
            onDeviceRecognitionAvailable = onDeviceAvailable,
            isDefaultAssistant = isDefaultAssistant,
        )
    }

    private fun isSelectedDefaultAssistant(context: Context): Boolean = try {
        val assistant = Settings.Secure.getString(context.contentResolver, "assistant").orEmpty()
        val voiceInteraction = Settings.Secure.getString(context.contentResolver, "voice_interaction_service").orEmpty()
        assistant.contains(context.packageName, ignoreCase = true) ||
            voiceInteraction.contains(context.packageName, ignoreCase = true)
    } catch (_: Exception) {
        false
    }

    private fun isAccessibilityServiceEnabled(context: Context): Boolean {
        if (SupramaniAccessibilityService.instance != null) return true
        return try {
            val expected = "${context.packageName}/${SupramaniAccessibilityService::class.java.canonicalName}"
            val enabledServices = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ).orEmpty()
            val splitter = TextUtils.SimpleStringSplitter(':')
            splitter.setString(enabledServices)
            while (splitter.hasNext()) {
                if (splitter.next().equals(expected, ignoreCase = true)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }
}
