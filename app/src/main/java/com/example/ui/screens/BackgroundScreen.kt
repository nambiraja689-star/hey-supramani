package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import com.example.ui.theme.SupramaniIcons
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.AssistantPreferences
import com.example.core.BackgroundDiagnostics
import com.example.core.DeviceTestItem
import com.example.core.DeviceTestStatus
import com.example.core.PermissionSnapshot
import com.example.core.WakeEngineMode
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MintContainer
import com.example.ui.theme.PulseMint
import com.example.ui.theme.VoidObsidian
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackgroundScreen(
    preferences: AssistantPreferences,
    diagnostics: BackgroundDiagnostics,
    permissions: PermissionSnapshot,
    backgroundTests: List<DeviceTestItem>,
    onToggleBackgroundAssistant: (Boolean) -> Unit,
    onToggleWakeWord: (Boolean) -> Unit,
    onPauseResumeService: () -> Unit,
    onStopMicImmediately: () -> Unit,
    onChangeSensitivity: (Float) -> Unit,
    onSelectTimeout: (Int) -> Unit,
    onToggleAutoResume: (Boolean) -> Unit,
    onTogglePreferOffline: (Boolean) -> Unit,
    onRequestMic: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onMoveToBackground: () -> Unit,
    onCycleBackgroundTest: (Int, DeviceTestStatus) -> Unit,
    modifier: Modifier = Modifier,
) {
    val timeFormat = remember { SimpleDateFormat("dd MMM • HH:mm:ss", Locale.getDefault()) }

    val sensitivityLabel = when {
        preferences.wakeSensitivity < 0.4f -> "Strict (fewer false wakes)"
        preferences.wakeSensitivity > 0.78f -> "Sensitive (soft/fast speech)"
        else -> "Balanced"
    }

    val screenOffAvailability = when {
        !permissions.microphoneGranted -> "Unavailable (Microphone permission missing)"
        diagnostics.isBatterySaverOn -> "Restricted (Battery Saver active — OS may pause)"
        !permissions.batteryUnrestricted -> "Limited (Enable Unrestricted battery for Samsung)"
        else -> "Permitted when allowed by Samsung/Android (pending real device test)"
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
                    text = "BACKGROUND ASSISTANT",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Always-available foreground service & Samsung health",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Live Service Health Hero Card
            val serviceColor = if (diagnostics.serviceRunning) PulseMint else MaterialTheme.colorScheme.outline
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (diagnostics.serviceRunning) MintContainer.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, serviceColor.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = SupramaniIcons.PowerSettingsNew,
                                contentDescription = null,
                                tint = serviceColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (diagnostics.serviceRunning) "SERVICE RUNNING" else "SERVICE STOPPED",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (diagnostics.serviceRunning) PulseMint else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = (if (diagnostics.isNetworkAvailable) ElectricCyan else CautionAmber).copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (diagnostics.isNetworkAvailable) SupramaniIcons.Wifi else SupramaniIcons.WifiOff,
                                    contentDescription = null,
                                    tint = if (diagnostics.isNetworkAvailable) ElectricCyan else CautionAmber,
                                    modifier = Modifier.size(12.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (diagnostics.isNetworkAvailable) "ONLINE + LOCAL" else "OFFLINE LOCAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (diagnostics.isNetworkAvailable) ElectricCyan else CautionAmber,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    MetricRow("Current Listening Engine", diagnostics.engineLabel, ElectricCyan)
                    MetricRow("Service Status", diagnostics.statusMessage, MaterialTheme.colorScheme.onSurface)
                    MetricRow("Last Heard", diagnostics.lastHeardText.ifBlank { "—" }, ElectricCyan)
                    if (diagnostics.lastHeardCommand.isNotBlank()) {
                        MetricRow("Last Command", diagnostics.lastHeardCommand, MaterialTheme.colorScheme.onSurface)
                    }
                    if (!diagnostics.lastError.isNullOrBlank()) {
                        MetricRow("Last Error", diagnostics.lastError, AlertCoral)
                    }
                    MetricRow(
                        "Screen-Off Detection",
                        screenOffAvailability,
                        if (permissions.batteryUnrestricted && !diagnostics.isBatterySaverOn) PulseMint else CautionAmber,
                    )
                    MetricRow(
                        "Last Activation",
                        if (diagnostics.lastActivationTimeMs > 0L) timeFormat.format(Date(diagnostics.lastActivationTimeMs)) else "Never",
                        MaterialTheme.colorScheme.onSurface,
                    )
                    MetricRow(
                        "Last Interruption",
                        if (diagnostics.lastInterruptionTimeMs > 0L) {
                            "${timeFormat.format(Date(diagnostics.lastInterruptionTimeMs))} • ${diagnostics.lastInterruptionReason}"
                        } else {
                            diagnostics.lastInterruptionReason
                        },
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MetricRow("OS Restarts Logged", diagnostics.serviceRestartCount.toString(), ElectricCyan)

                    if (diagnostics.serviceRunning) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = onPauseResumeService,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("bg_pause_resume_button"),
                            ) {
                                Icon(
                                    imageVector = SupramaniIcons.PauseCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (diagnostics.engineMode == WakeEngineMode.PAUSED) "Resume" else "Pause")
                            }
                            Button(
                                onClick = onStopMicImmediately,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AlertCoral,
                                    contentColor = VoidObsidian,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("bg_stop_mic_button"),
                            ) {
                                Icon(
                                    imageVector = SupramaniIcons.StopCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop Mic")
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onMoveToBackground,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = VoidObsidian,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("bg_minimize_button"),
                        ) {
                            Text("Minimize & Run in Background")
                        }
                    }
                }
            }

            // Master Controls Card
            BgSectionCard("Master Background Controls", SupramaniIcons.Hearing) {
                BgSwitchRow(
                    title = "Background Assistant",
                    subtitle = "Runs visible foreground mic service when UI is minimized or switched away.",
                    checked = preferences.backgroundAssistantEnabled || diagnostics.serviceRunning,
                    onCheckedChange = onToggleBackgroundAssistant,
                    tag = "bg_master_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                BgSwitchRow(
                    title = "Wake Word (\"Hey Supramani\")",
                    subtitle = "On-device keyword spotting without continuous audio upload.",
                    checked = preferences.wakeWordEnabled || diagnostics.serviceRunning,
                    onCheckedChange = onToggleWakeWord,
                    tag = "bg_wake_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                BgSwitchRow(
                    title = "Auto-Resume Listening",
                    subtitle = "Re-arm wake listener automatically after Supramani speaks.",
                    checked = preferences.autoResumeListening,
                    onCheckedChange = onToggleAutoResume,
                    tag = "bg_autoresume_switch",
                )
                Spacer(modifier = Modifier.height(8.dp))
                BgSwitchRow(
                    title = "Prefer Offline Speech Engine",
                    subtitle = "Requests on-device recognition when installed to save data & battery.",
                    checked = preferences.preferOfflineWakeEngine,
                    onCheckedChange = onTogglePreferOffline,
                    tag = "bg_offline_switch",
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Wake Sensitivity", style = MaterialTheme.typography.bodyMedium)
                    Text(sensitivityLabel, style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                }
                Slider(
                    value = preferences.wakeSensitivity,
                    onValueChange = onChangeSensitivity,
                    valueRange = 0.2f..1.0f,
                    colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan),
                )

                Spacer(modifier = Modifier.height(8.dp))
                Text("Automatic Command Listening Timeout", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(6, 10, 15, 20).forEach { seconds ->
                        val selected = preferences.listeningTimeoutSeconds == seconds
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectTimeout(seconds) },
                            label = { Text("${seconds}s") },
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
            }

            // Permissions & Battery Status Card
            BgSectionCard("System Health & Readiness", SupramaniIcons.GraphicEq) {
                StatusActionLine(
                    icon = SupramaniIcons.Mic,
                    title = "Microphone Permission",
                    ok = permissions.microphoneGranted,
                    okLabel = "Granted",
                    actionLabel = "Grant",
                    onClick = onRequestMic,
                )
                Spacer(modifier = Modifier.height(8.dp))
                StatusActionLine(
                    icon = Icons.Rounded.Notifications,
                    title = "Notification Permission",
                    ok = permissions.notificationsGranted,
                    okLabel = "Allowed",
                    actionLabel = "Allow",
                    onClick = onRequestNotifications,
                )
                Spacer(modifier = Modifier.height(8.dp))
                StatusActionLine(
                    icon = if (permissions.batteryUnrestricted) SupramaniIcons.BatteryFull else SupramaniIcons.BatteryAlert,
                    title = "Battery Optimization",
                    ok = permissions.batteryUnrestricted,
                    okLabel = "Unrestricted",
                    actionLabel = "Fix",
                    onClick = onRequestBatteryOptimization,
                )
            }

            // Samsung One UI Reliability Guide
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = AmberContainer.copy(alpha = 0.5f),
                border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = CautionAmber,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Samsung One UI Battery Guide",
                            style = MaterialTheme.typography.labelLarge,
                            color = CautionAmber,
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "1. Open App Info > Battery > select Unrestricted.\n2. Device Care > Background usage limits > add Hey Supramani to Never sleeping apps.\n3. Disable Adaptive Battery throttling if wake stops while screen is off.\nNote: Samsung may still terminate background mic sessions under critical power saving. Notification reactivation is always available.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenAppSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("open_samsung_app_info"),
                    ) {
                        Text("Open App Battery Settings")
                    }
                }
            }

            // Privacy Guarantee Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, PulseMint.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = SupramaniIcons.Shield,
                        contentDescription = null,
                        tint = PulseMint,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Privacy guarantee: No hidden recording, no deceptive keep-alive hacks, and no continuous cloud audio uploads. The microphone indicator stays visible whenever listening is active.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 10 Mandatory Background Test Scenarios
            Text(
                text = "SAMSUNG BACKGROUND TEST SCENARIOS (10)",
                style = MaterialTheme.typography.labelMedium,
                color = ElectricCyan,
            )
            Text(
                text = "Tap each scenario after testing on your physical Samsung device to record the honest outcome.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            backgroundTests.forEach { item ->
                val color = when (item.status) {
                    DeviceTestStatus.PASSED -> PulseMint
                    DeviceTestStatus.NEEDS_WORK -> AlertCoral
                    DeviceTestStatus.PENDING_REAL_DEVICE -> CautionAmber
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCycleBackgroundTest(item.id, item.status) }
                        .heightIn(min = 56.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.bodyMedium)
                            Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = color.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = item.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = color,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun BgSectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
                Icon(icon, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun MetricRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.42f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = valueColor,
            modifier = Modifier.weight(0.58f),
        )
    }
}

@Composable
private fun BgSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = VoidObsidian, checkedTrackColor = ElectricCyan),
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
private fun StatusActionLine(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    ok: Boolean,
    okLabel: String,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (ok) PulseMint else ElectricCyan, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (ok) {
            Surface(shape = RoundedCornerShape(8.dp), color = PulseMint.copy(alpha = 0.16f)) {
                Text(
                    text = okLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = PulseMint,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        } else {
            OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(actionLabel)
            }
        }
    }
}
