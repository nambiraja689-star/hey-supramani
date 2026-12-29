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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import com.example.ui.theme.SupramaniIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.DeviceTestItem
import com.example.core.DeviceTestStatus
import com.example.core.PermissionSnapshot
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PulseMint
import com.example.ui.theme.VoidObsidian

@Composable
fun ControlsScreen(
    permissions: PermissionSnapshot,
    wakeServiceRunning: Boolean,
    wakeServiceStatus: String,
    deviceTests: List<DeviceTestItem>,
    onRequestMicrophone: () -> Unit,
    onRequestNotifications: () -> Unit,
    onRequestContacts: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    onCycleDeviceTest: (Int, DeviceTestStatus) -> Unit,
    onRefreshStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "AUTOMATION DASHBOARD",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Permissions, wake engine & device test tracker",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onRefreshStatus,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Refresh")
                }
            }

            // Honest Samsung / Screen-off guidance banner
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = AmberContainer.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, CautionAmber.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = CautionAmber,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Screen-Off & Samsung Status",
                            style = MaterialTheme.typography.labelLarge,
                            color = CautionAmber,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Wake service status: $wakeServiceStatus (${if (wakeServiceRunning) "ACTIVE" else "IDLE"}). Screen-on wake works via the visible foreground microphone service. Screen-off wake depends on Samsung/OEM battery policies and is NOT claimed verified until tested on your physical device. Notification activation is always available as fallback.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            SectionHeader("PERMISSIONS & AUTHORIZATION")

            PermissionRowCard(
                icon = SupramaniIcons.Mic,
                title = "Microphone",
                description = "Required for voice commands & foreground wake listening.",
                granted = permissions.microphoneGranted,
                buttonLabel = "Grant",
                tag = "perm_mic_button",
                onAction = onRequestMicrophone,
            )

            PermissionRowCard(
                icon = Icons.Rounded.Notifications,
                title = "Notifications",
                description = "Shows the visible mic indicator & tap-to-activate fallback.",
                granted = permissions.notificationsGranted,
                buttonLabel = "Allow",
                tag = "perm_notif_button",
                onAction = onRequestNotifications,
            )

            PermissionRowCard(
                icon = SupramaniIcons.Contacts,
                title = "Contacts",
                description = "Find contacts like Amma or Ravi before calling or messaging.",
                granted = permissions.contactsGranted,
                buttonLabel = "Allow",
                tag = "perm_contacts_button",
                onAction = onRequestContacts,
            )

            PermissionRowCard(
                icon = SupramaniIcons.AccessibilityNew,
                title = "Accessibility Voice Control (Optional)",
                description = "User-triggered only: Back, Home, Recents, Scroll, Screenshot, Lock & safe non-password typing. Never reads passwords, OTPs, or private messages.",
                granted = permissions.accessibilityEnabled,
                buttonLabel = "Enable",
                tag = "perm_accessibility_button",
                onAction = onOpenAccessibilitySettings,
            )

            PermissionRowCard(
                icon = if (permissions.batteryUnrestricted) SupramaniIcons.BatteryFull else SupramaniIcons.BatteryAlert,
                title = "Battery Optimization Settings",
                description = "Opens system Battery Settings so you can choose Unrestricted if desired.",
                granted = permissions.batteryUnrestricted,
                buttonLabel = "Open",
                tag = "perm_battery_button",
                onAction = onRequestBatteryOptimization,
            )

            // Zero-permission privacy & security note
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, PulseMint.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        imageVector = SupramaniIcons.Shield,
                        contentDescription = null,
                        tint = PulseMint,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Reduced Permissions for Security",
                            style = MaterialTheme.typography.labelLarge,
                            color = PulseMint,
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = "Direct Call (CALL_PHONE), Send SMS (SEND_SMS), Device Admin, Boot auto-start, and direct battery-exemption prompts were removed. Calls open the system dialer (ACTION_DIAL), SMS opens your messaging app (ACTION_SENDTO), and Screen Lock uses optional Accessibility only.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            SectionHeader("REAL DEVICE TEST TRACKER (12 CHECKS)")
            Text(
                text = "Tap any item after testing on your physical Samsung/Android device to record its status honestly.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            deviceTests.forEach { item ->
                val statusColor = when (item.status) {
                    DeviceTestStatus.PASSED -> PulseMint
                    DeviceTestStatus.NEEDS_WORK -> AlertCoral
                    DeviceTestStatus.PENDING_REAL_DEVICE -> CautionAmber
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCycleDeviceTest(item.id, item.status) }
                        .heightIn(min = 56.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${item.id}. ${item.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = item.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = statusColor.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = item.status.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = statusColor,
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
private fun SectionHeader(title: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = SupramaniIcons.VerifiedUser,
            contentDescription = null,
            tint = ElectricCyan,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = ElectricCyan,
        )
    }
}

@Composable
private fun PermissionRowCard(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    buttonLabel: String,
    tag: String,
    onAction: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (granted) PulseMint.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (granted) PulseMint else ElectricCyan,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Enabled",
                    tint = PulseMint,
                    modifier = Modifier.size(26.dp),
                )
            } else {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = VoidObsidian,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag(tag),
                ) {
                    Text(buttonLabel)
                }
            }
        }
    }
}
