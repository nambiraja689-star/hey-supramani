package com.example.device

import android.app.KeyguardManager
import android.app.SearchManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.MediaStore
import android.provider.Settings
import com.example.core.DeviceAction
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class ActionOutcome(
    val success: Boolean,
    val message: String,
    val actionLabel: String,
)

/**
 * Executes strictly allowlisted Android phone control actions.
 * Returns transparent, user-readable explanations whenever a permission, service,
 * or device capability is missing.
 */
class DeviceActionExecutor(private val context: Context) {

    private val commonAppPackages = mapOf(
        "youtube" to listOf("com.google.android.youtube"),
        "chrome" to listOf("com.android.chrome"),
        "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "instagram" to listOf("com.instagram.android"),
        "maps" to listOf("com.google.android.apps.maps"),
        "google maps" to listOf("com.google.android.apps.maps"),
        "gmail" to listOf("com.google.android.gm"),
        "telegram" to listOf("org.telegram.messenger"),
        "spotify" to listOf("com.spotify.music"),
        "gallery" to listOf("com.sec.android.gallery3d", "com.google.android.apps.photos"),
        "photos" to listOf("com.google.android.apps.photos", "com.sec.android.gallery3d"),
        "camera" to listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera"),
        "clock" to listOf("com.sec.android.app.clockpackage", "com.google.android.deskclock"),
        "calculator" to listOf("com.sec.android.app.popupcalculator", "com.google.android.calculator"),
        "phone" to listOf("com.samsung.android.dialer", "com.google.android.dialer"),
        "dialer" to listOf("com.samsung.android.dialer", "com.google.android.dialer"),
        "contacts" to listOf("com.samsung.android.app.contacts", "com.google.android.contacts"),
        "messages" to listOf("com.google.android.apps.messaging", "com.samsung.android.messaging"),
        "files" to listOf("com.sec.android.app.myfiles", "com.google.android.apps.nbu.files"),
        "calendar" to listOf("com.samsung.android.calendar", "com.google.android.calendar"),
        "notes" to listOf("com.samsung.android.app.notes", "com.google.android.keep"),
        "play store" to listOf("com.android.vending"),
    )

    fun listInstalledAppLabels(): List<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val pm = context.packageManager
        return runCatching {
            pm.queryIntentActivities(intent, 0)
                .map { it.loadLabel(pm).toString().trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .sorted()
        }.getOrDefault(emptyList())
    }

    fun execute(action: DeviceAction): ActionOutcome = when (action) {
        DeviceAction.None -> ActionOutcome(true, "", "Chat")
        is DeviceAction.OpenApp -> launchApp(action.appName, action.packageHint)
        DeviceAction.NavigateBack -> runAccessibility("Back") {
            if (it.goBack()) ActionOutcome(true, "Went back.", "Back")
            else ActionOutcome(false, "Back gesture could not be performed.", "Back")
        }
        DeviceAction.NavigateHome -> {
            val acc = SupramaniAccessibilityService.instance
            if (acc != null && acc.goHome()) {
                ActionOutcome(true, "Opened home screen.", "Home")
            } else {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivitySafe(homeIntent, "Opened home screen.", "Could not open home screen.", "Home")
            }
        }
        DeviceAction.NavigateRecents -> runAccessibility("Recents") {
            if (it.openRecents()) ActionOutcome(true, "Opened recent apps.", "Recents")
            else ActionOutcome(false, "Recent apps action failed.", "Recents")
        }
        DeviceAction.ScrollUp -> runAccessibility("Scroll Up") {
            if (it.scroll(down = false)) ActionOutcome(true, "Scrolled up.", "Scroll Up")
            else ActionOutcome(false, "Scroll up gesture failed.", "Scroll Up")
        }
        DeviceAction.ScrollDown -> runAccessibility("Scroll Down") {
            if (it.scroll(down = true)) ActionOutcome(true, "Scrolled down.", "Scroll Down")
            else ActionOutcome(false, "Scroll down gesture failed.", "Scroll Down")
        }
        DeviceAction.LockScreen -> lockScreenAuthorized()
        DeviceAction.TakeScreenshot -> runAccessibility("Screenshot") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && it.takeScreenshot()) {
                ActionOutcome(true, "Screenshot taken.", "Screenshot")
            } else {
                ActionOutcome(false, "Screenshot requires Android 9+ with Accessibility enabled.", "Screenshot")
            }
        }
        DeviceAction.WakeScreen -> ActionOutcome(
            true,
            "Screen wake uses authorized display flags while active; Android security prevents bypassing lock-screen unlock.",
            "Wake Screen",
        )
        DeviceAction.AuthenticateUser -> checkKeyguardStatus()
        is DeviceAction.TypeText -> typeTextSafe(action.text, replace = false)
        is DeviceAction.EditText -> typeTextSafe(action.text, replace = true)
        DeviceAction.ClearText -> runAccessibility("Clear Text") {
            val (ok, msg) = it.clearFocusedText()
            ActionOutcome(ok, msg, "Clear Text")
        }
        is DeviceAction.CopyText -> copyToClipboard(action.text)
        DeviceAction.PasteText -> pasteFromClipboard()
        is DeviceAction.FindAndCall -> initiateCall(action)
        is DeviceAction.ComposeSms -> sendOrComposeSms(action)
        is DeviceAction.ComposeWhatsApp -> openWhatsAppCompose(action)
        DeviceAction.OpenWifiSettings -> openSettings(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_WIFI else Settings.ACTION_WIFI_SETTINGS,
            Settings.ACTION_WIFI_SETTINGS,
            "Opened Wi-Fi settings.",
            "Wi-Fi Settings",
        )
        DeviceAction.OpenBluetoothSettings -> openSettings(
            Settings.ACTION_BLUETOOTH_SETTINGS,
            Settings.ACTION_SETTINGS,
            "Opened Bluetooth settings.",
            "Bluetooth Settings",
        )
        DeviceAction.OpenDisplaySettings -> openSettings(
            Settings.ACTION_DISPLAY_SETTINGS,
            Settings.ACTION_SETTINGS,
            "Opened Display settings.",
            "Display Settings",
        )
        is DeviceAction.SetVolume -> adjustVolume(action.direction, action.percent)
        DeviceAction.CheckBattery -> readBatteryStatus()
        is DeviceAction.SetAlarm -> setAlarm(action.hour, action.minute, action.label)
        is DeviceAction.CreateReminder -> createCalendarReminder(action.title, action.notes)
        is DeviceAction.OpenWebsite -> openWebsite(action.urlOrQuery)
        is DeviceAction.WebSearch -> webSearch(action.query)
        DeviceAction.StopListening -> ActionOutcome(true, "Stopped active listening.", "Stop")
    }

    private fun launchApp(rawName: String, packageHint: String?): ActionOutcome {
        val canonical = com.example.core.OfflineCommandParser.canonicalAppName(rawName)
        val name = canonical.trim().lowercase()
        val pm = context.packageManager

        // Special system intents for Settings & Camera
        if (name.contains("setting")) {
            return openSettings(Settings.ACTION_SETTINGS, Settings.ACTION_SETTINGS, "Opened Settings.", "Open Settings")
        }
        if (name == "camera") {
            val cameraIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            if (cameraIntent.resolveActivity(pm) != null) {
                return startActivitySafe(cameraIntent, "Opened Camera.", "Could not open Camera.", "Open Camera")
            }
        }

        // Package hint or curated popular app hints
        val candidatePackages = buildList {
            if (!packageHint.isNullOrBlank()) add(packageHint)
            commonAppPackages.entries.firstOrNull { name.contains(it.key) }?.value?.let { addAll(it) }
        }
        for (pkg in candidatePackages) {
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return startActivitySafe(launch, "Opened $rawName.", "Failed to open $rawName.", "Open $rawName")
            }
        }

        // Dynamic search across scoped launcher apps
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val matches = runCatching { pm.queryIntentActivities(mainIntent, 0) }.getOrDefault(emptyList())
        val matched = matches.firstOrNull {
            val label = it.loadLabel(pm).toString().lowercase()
            label == name || label.contains(name) || name.contains(label)
        }
        if (matched != null) {
            val launch = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(matched.activityInfo.packageName, matched.activityInfo.name)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val label = matched.loadLabel(pm).toString()
            return startActivitySafe(launch, "Opened $label.", "Failed to launch $label.", "Open $label")
        }

        return ActionOutcome(
            false,
            "I couldn't find '$rawName' installed on this device.",
            "Open App Failed",
        )
    }

    private fun lockScreenAuthorized(): ActionOutcome {
        val acc = SupramaniAccessibilityService.instance
        if (acc != null && acc.lockScreen()) {
            return ActionOutcome(true, "Screen locked safely.", "Lock Screen")
        }
        return ActionOutcome(
            false,
            "Enable optional 'Hey Supramani Voice Control' in the Controls tab to lock the screen by voice.",
            "Lock Screen",
        )
    }

    private fun checkKeyguardStatus(): ActionOutcome {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isSecure = km?.isDeviceSecure == true
        val message = if (isSecure) {
            "Your device lock screen is protected. Use your configured PIN, password, or biometric prompt — Supramani never bypasses or stores credentials."
        } else {
            "No secure device lock is configured in Android Settings."
        }
        return ActionOutcome(true, message, "Security Check")
    }

    private fun typeTextSafe(text: String, replace: Boolean): ActionOutcome {
        val acc = SupramaniAccessibilityService.instance
        if (acc == null) {
            copyToClipboard(text)
            return ActionOutcome(
                false,
                "Accessibility Service is off, so I copied '$text' to your clipboard instead. Enable it in Controls for direct typing.",
                "Type Text",
            )
        }
        val (ok, msg) = acc.setFocusedText(text, replaceExisting = replace)
        if (!ok && msg.contains("copied", ignoreCase = true)) {
            copyToClipboard(text)
        }
        return ActionOutcome(ok, msg, if (replace) "Edit Text" else "Type Text")
    }

    private fun copyToClipboard(text: String): ActionOutcome {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ActionOutcome(false, "Clipboard service unavailable.", "Copy")
        cm.setPrimaryClip(ClipData.newPlainText("Hey Supramani", text))
        return ActionOutcome(true, "Copied to clipboard.", "Copy")
    }

    private fun pasteFromClipboard(): ActionOutcome {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ActionOutcome(false, "Clipboard service unavailable.", "Paste")
        val clip = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (clip.isBlank()) return ActionOutcome(false, "Your clipboard is currently empty.", "Paste")
        return typeTextSafe(clip, replace = false)
    }

    private fun initiateCall(action: DeviceAction.FindAndCall): ActionOutcome {
        val rawNumber = action.resolvedNumber?.takeIf { it.isNotBlank() }
            ?: return ActionOutcome(false, "No phone number selected for ${action.contactQuery}.", "Call")
        val number = rawNumber.replace(Regex("[^0-9+*#,-]"), "")
        if (number.isBlank()) {
            return ActionOutcome(false, "The phone number for ${action.contactQuery} is invalid.", "Call")
        }
        val intent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startActivitySafe(
            intent,
            "Opened dialer for ${action.resolvedName ?: action.contactQuery}. Review and tap Call to place the call.",
            "Could not start the phone dialer.",
            "Call",
        )
    }

    private fun sendOrComposeSms(action: DeviceAction.ComposeSms): ActionOutcome {
        val number = action.resolvedNumber?.replace(Regex("[^0-9+*#,-]"), "").orEmpty()
        val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).apply {
            putExtra("sms_body", action.messageBody)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startActivitySafe(
            smsIntent,
            "Opened SMS draft to ${action.resolvedName ?: action.contactQuery}. Please review and tap Send.",
            "Could not open SMS composer on this device.",
            "Compose SMS",
        )
    }

    private fun openWhatsAppCompose(action: DeviceAction.ComposeWhatsApp): ActionOutcome {
        val encodedText = URLEncoder.encode(action.messageBody, StandardCharsets.UTF_8.name())
        val digits = action.resolvedNumber?.replace(Regex("[^0-9]"), "").orEmpty()
        val intent = if (digits.length >= 10) {
            val formatted = if (digits.length == 10) "91$digits" else digits
            Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=$formatted&text=$encodedText"))
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage("com.whatsapp")
                putExtra(Intent.EXTRA_TEXT, action.messageBody)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return startActivitySafe(
            intent,
            "WhatsApp message draft opened for ${action.resolvedName ?: action.contactQuery}. Review and tap Send.",
            "WhatsApp is not installed or could not be opened.",
            "WhatsApp",
        )
    }

    private fun adjustVolume(direction: String, percent: Int?): ActionOutcome {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return ActionOutcome(false, "Audio service unavailable.", "Volume")
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        return when (direction.lowercase()) {
            "up", "increase" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Turned media volume up.", "Volume Up")
            }
            "down", "decrease" -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Turned media volume down.", "Volume Down")
            }
            "mute" -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Muted media volume.", "Mute")
            }
            "max", "full" -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, max, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Set media volume to maximum.", "Volume Max")
            }
            "set" -> {
                val p = (percent ?: 50).coerceIn(0, 100)
                val target = (max * p) / 100
                am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Set media volume to $p%.", "Volume $p%")
            }
            else -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_SAME, AudioManager.FLAG_SHOW_UI)
                ActionOutcome(true, "Showing volume controls.", "Volume")
            }
        }
    }

    private fun readBatteryStatus(): ActionOutcome {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            ?: return ActionOutcome(false, "Battery service unavailable.", "Battery")
        val level = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val charging = bm.isCharging
        val chargeText = if (charging) "charging right now" else "not charging"
        val message = if (level in 0..100) {
            "Battery is at $level% and $chargeText."
        } else {
            "Battery status is unavailable on this device."
        }
        return ActionOutcome(level in 0..100, message, "Battery")
    }

    private fun setAlarm(hour: Int, minute: Int, label: String): ActionOutcome {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        val formattedTime = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
        return startActivitySafe(
            intent,
            "Opened alarm setup for $formattedTime ($label).",
            "No alarm clock app found to handle this request.",
            "Alarm $formattedTime",
        )
    }

    private fun createCalendarReminder(title: String, notes: String): ActionOutcome {
        val start = System.currentTimeMillis() + 3_600_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title)
            putExtra(CalendarContract.Events.DESCRIPTION, notes)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 1_800_000L)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startActivitySafe(
            intent,
            "Opened reminder draft: '$title'. Adjust the time and tap Save.",
            "No calendar app available to create a reminder.",
            "Reminder",
        )
    }

    private fun openWebsite(rawUrl: String): ActionOutcome {
        val trimmed = rawUrl.trim()
        val candidate = when {
            trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true) -> trimmed
            trimmed.contains("://") || trimmed.startsWith("javascript:", true) ||
                trimmed.startsWith("data:", true) || trimmed.startsWith("file:", true) ||
                trimmed.startsWith("content:", true) || trimmed.startsWith("intent:", true) -> {
                return ActionOutcome(false, "Blocked unsupported link scheme for safety.", "Open Web")
            }
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())}"
        }
        val parsed = Uri.parse(candidate)
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host
        if ((scheme != "https" && scheme != "http") || host.isNullOrBlank()) {
            return ActionOutcome(false, "Blocked invalid web URL for safety.", "Open Web")
        }
        val intent = Intent(Intent.ACTION_VIEW, parsed).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return startActivitySafe(intent, "Opened $candidate.", "Could not open a browser for that link.", "Open Web")
    }

    private fun webSearch(query: String): ActionOutcome {
        val searchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            putExtra(SearchManager.QUERY, query)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        if (searchIntent.resolveActivity(context.packageManager) != null) {
            return startActivitySafe(searchIntent, "Searching for '$query'.", "Web search failed.", "Search")
        }
        return openWebsite(query)
    }

    private fun openSettings(primary: String, fallback: String, okMsg: String, label: String): ActionOutcome {
        val primaryIntent = Intent(primary).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        if (primaryIntent.resolveActivity(context.packageManager) != null) {
            return startActivitySafe(primaryIntent, okMsg, "Could not open settings.", label)
        }
        val fallbackIntent = Intent(fallback).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }
        return startActivitySafe(fallbackIntent, okMsg, "Could not open settings.", label)
    }

    private fun runAccessibility(
        label: String,
        block: (SupramaniAccessibilityService) -> ActionOutcome,
    ): ActionOutcome {
        val service = SupramaniAccessibilityService.instance
            ?: return ActionOutcome(
                false,
                "Enable 'Hey Supramani Voice Control' in Accessibility Settings (Controls tab) to use $label.",
                label,
            )
        return block(service)
    }

    private fun startActivitySafe(
        intent: Intent,
        okMsg: String,
        failMsg: String,
        label: String,
    ): ActionOutcome = try {
        context.startActivity(intent)
        ActionOutcome(true, okMsg, label)
    } catch (e: Exception) {
        ActionOutcome(false, "$failMsg (${e.localizedMessage ?: "no handler"})", label)
    }
}
