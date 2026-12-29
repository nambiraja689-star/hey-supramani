package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AssistantPreferences
import com.example.core.PermissionSnapshot
import com.example.core.VoiceLanguage
import com.example.security.SpeakerEnrollmentState
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PulseMint
import com.example.ui.theme.SupramaniIcons
import com.example.ui.theme.VoidObsidian

@Composable
fun SettingsScreen(
    preferences: AssistantPreferences,
    diagnostics: com.example.core.BackgroundDiagnostics,
    permissions: PermissionSnapshot,
    speakerState: SpeakerEnrollmentState,
    enrollmentStatus: String?,
    wakeServiceRunning: Boolean,
    onToggleWakeWord: (Boolean) -> Unit,
    onStopImmediately: () -> Unit,
    onChangeSensitivity: (Float) -> Unit,
    onClearLastError: () -> Unit,
    onOpenDefaultAssistantSettings: () -> Unit,
    onEnrollVoice: () -> Unit,
    onTestVoiceMatch: () -> Unit,
    onSetFallbackPin: () -> Unit,
    onClearVoiceProfile: () -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onToggleSpeakResponses: (Boolean) -> Unit,
    onToggleActivationChime: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleSaveHistory: (Boolean) -> Unit,
    onChangeSpeechRate: (Float) -> Unit,
    onTestVoice: () -> Unit,
    onClearSession: () -> Unit,
    onClearAllHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val wakePhrases = listOf(
        "Hey Supramani",
        "Supramani",
    )
    val sensitivityPct = (preferences.wakeSensitivity * 100).toInt()
    val sensitivityMode = when {
        preferences.wakeSensitivity < 0.4f -> "Strict"
        preferences.wakeSensitivity > 0.78f -> "Sensitive"
        else -> "Balanced"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column {
                Text(
                    text = "ASSISTANT SETTINGS",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Offline Vosk wake word • ta-IN & en-IN commands",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Single Master ON/OFF Background Assistant Switch + Live Heard & Errors
            SettingsCard(title = "Background Assistant (ON / OFF)") {
                SwitchRow(
                    title = "Hey Supramani Background Listening",
                    subtitle = if (wakeServiceRunning) {
                        "RUNNING — ${diagnostics.engineLabel}. No SpeechRecognizer loop or waiting beeps."
                    } else {
                        "OFF — turn ON to start continuous offline Vosk wake-word listening."
                    },
                    checked = wakeServiceRunning,
                    onCheckedChange = onToggleWakeWord,
                    testTag = "settings_wake_switch",
                )
                if (wakeServiceRunning) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = onStopImmediately,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AlertCoral,
                            contentColor = VoidObsidian,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("settings_stop_button"),
                    ) {
                        Icon(
                            imageVector = SupramaniIcons.StopCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Stop Listening Immediately")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                // Live heard text / command / error monitor
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (!diagnostics.lastError.isNullOrBlank()) AlertCoral.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("live_status_panel"),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "STATUS: ${diagnostics.statusMessage}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (wakeServiceRunning) PulseMint else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Engine: ${diagnostics.engineLabel} • Commands: ${diagnostics.commandLocalesLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Heard: ${diagnostics.lastHeardText.ifBlank { "—" }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ElectricCyan,
                            modifier = Modifier.testTag("last_heard_text"),
                        )
                        if (diagnostics.lastHeardCommand.isNotBlank()) {
                            Text(
                                text = "Command: \"${diagnostics.lastHeardCommand}\"",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (diagnostics.lastActionResult.isNotBlank()) {
                            Text(
                                text = "Result: ${diagnostics.lastActionResult}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PulseMint,
                            )
                        }
                        if (!diagnostics.lastError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Error: ${diagnostics.lastError}",
                                style = MaterialTheme.typography.bodySmall,
                                color = AlertCoral,
                                modifier = Modifier.testTag("last_error_text"),
                            )
                            OutlinedButton(
                                onClick = onClearLastError,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCoral),
                                border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.5f)),
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text("Clear Error")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Wake Sensitivity ($sensitivityMode)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$sensitivityPct%",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                    )
                }
                Slider(
                    value = preferences.wakeSensitivity,
                    onValueChange = onChangeSensitivity,
                    valueRange = 0.2f..1.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = ElectricCyan,
                    ),
                    modifier = Modifier.testTag("settings_wake_sensitivity_slider"),
                )
                Text(
                    text = "Strict reduces false triggers; Sensitive catches softer speech. Updates live with zero mic restart.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Wake flow: Offline Vosk waits silently → detects ${wakePhrases.joinToString(" / ") { "\"$it\"" }} → beeps once → says \"சொல்லுங்க\" → listens in ta-IN & en-IN → opens the named app (e.g., கேமரா = Camera).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Stop phrases: \"stop listening\", \"go to sleep\", \"niruthu\", \"pothum\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = PulseMint,
                )
            }

            // Default Digital Assistant Card (VoiceInteractionService)
            SettingsCard(title = "Default Digital Assistant") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = SupramaniIcons.VerifiedUser,
                        contentDescription = null,
                        tint = if (permissions.isDefaultAssistant) PulseMint else ElectricCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (permissions.isDefaultAssistant) {
                            "Hey Supramani is selected as your default assistant."
                        } else {
                            "Not selected yet. Implements VoiceInteractionService so you can pick Hey Supramani as your phone's default assistant."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenDefaultAssistantSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_default_assistant_button"),
                ) {
                    Text("Choose Default Assistant")
                }
            }

            // Voice Enrollment & PIN Fallback Card
            SettingsCard(title = "Voice Enrollment & Fallback PIN") {
                Text(
                    text = buildString {
                        append(
                            if (speakerState.isEnrolled) {
                                "Voice enrolled locally (${speakerState.sampleCount} samples)"
                            } else {
                                "Voice not enrolled yet"
                            },
                        )
                        append(" • PIN: ")
                        append(if (speakerState.hasPin) "Set (SHA-256 hash)" else "Not set")
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (speakerState.isEnrolled) PulseMint else MaterialTheme.colorScheme.onSurface,
                )
                if (!enrollmentStatus.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = enrollmentStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Matches locally on-device with zero audio uploaded. If unsure, Hey Supramani asks for your PIN before confirmed actions. Note: lightweight acoustic matching is for convenience, not bank-grade biometrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onEnrollVoice,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = VoidObsidian,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("enroll_voice_button"),
                    ) {
                        Text(if (speakerState.isEnrolled) "Re-enroll" else "Enroll Voice")
                    }
                    OutlinedButton(
                        onClick = onSetFallbackPin,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("set_fallback_pin_button"),
                    ) {
                        Text(if (speakerState.hasPin) "Change PIN" else "Set PIN")
                    }
                }
                if (speakerState.isEnrolled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onTestVoiceMatch,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("test_voice_match_button"),
                        ) {
                            Text("Test Match")
                        }
                        OutlinedButton(
                            onClick = onClearVoiceProfile,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCoral),
                            border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        ) {
                            Text("Clear Voice")
                        }
                    }
                }
            }

            // Voice & Language Card
            SettingsCard(title = "Language & Voice") {
                Text(
                    text = "Recognition & response style",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    VoiceLanguage.entries.forEach { lang ->
                        val selected = preferences.voiceLanguage == lang
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang.nativeLabel) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = ElectricCyan,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                selectedBorderColor = ElectricCyan,
                                borderColor = MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                SwitchRow(
                    title = "Speak Responses Aloud",
                    subtitle = "Reads Supramani's replies using natural TTS.",
                    checked = preferences.speakResponses,
                    onCheckedChange = onToggleSpeakResponses,
                    testTag = "settings_tts_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                SwitchRow(
                    title = "Activation Chime",
                    subtitle = "Plays a short audio cue when wake phrase triggers.",
                    checked = preferences.activationChime,
                    onCheckedChange = onToggleActivationChime,
                    testTag = "settings_chime_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                SwitchRow(
                    title = "Keep Screen On While Open",
                    subtitle = "Prevents display sleep during voice testing sessions.",
                    checked = preferences.keepScreenOnWhileOpen,
                    onCheckedChange = onToggleKeepScreenOn,
                    testTag = "settings_screen_on_switch",
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Voice speed",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = String.format("%.2fx", preferences.speechRate),
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                    )
                }
                Slider(
                    value = preferences.speechRate,
                    onValueChange = onChangeSpeechRate,
                    valueRange = 0.75f..1.4f,
                    colors = SliderDefaults.colors(
                        thumbColor = ElectricCyan,
                        activeTrackColor = ElectricCyan,
                    ),
                )
                OutlinedButton(
                    onClick = onTestVoice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("test_voice_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Test Supramani Voice")
                }
            }

            // Privacy & Security Card
            SettingsCard(title = "Privacy & Security") {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = SupramaniIcons.Shield,
                        contentDescription = null,
                        tint = PulseMint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Safety rules: Never acts on banking, payment, UPI, wallet, password, or OTP screens. Asks confirmation before sending, calling, or deleting. No screen content is sent off-device. After reboot, shows a notification to resume instead of silently turning on the mic. Gemini receives only your spoken command text via Firebase AI Logic & App Check.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                SwitchRow(
                    title = "Save Command History Locally",
                    subtitle = "Store logs on-device in Room for your review.",
                    checked = preferences.saveHistoryLocally,
                    onCheckedChange = onToggleSaveHistory,
                    testTag = "settings_history_switch",
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onClearSession,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reset Chat")
                    }
                    OutlinedButton(
                        onClick = onClearAllHistory,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertCoral),
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Wipe Logs")
                    }
                }
            }

            // Identity Footer
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Hey Supramani • Allowlisted tool execution • Local wake matcher",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = SupramaniIcons.GraphicEq,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = VoidObsidian,
                checkedTrackColor = ElectricCyan,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}
