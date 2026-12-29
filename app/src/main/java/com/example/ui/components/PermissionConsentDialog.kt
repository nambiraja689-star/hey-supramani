package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import com.example.ui.theme.SupramaniIcons
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PulseMint
import com.example.ui.theme.VoidObsidian

enum class ConsentType(
    val title: String,
    val purpose: String,
    val privacyGuarantee: String,
    val confirmLabel: String,
) {
    MICROPHONE(
        title = "Microphone Permission",
        purpose = "Used only when you tap the mic orb or explicitly start a foreground \"Hey Supramani\" listening session.",
        privacyGuarantee = "A visible microphone notification stays active while listening. Audio is not continuously uploaded or secretly recorded. You can stop listening immediately anytime.",
        confirmLabel = "Continue",
    ),
    NOTIFICATIONS(
        title = "Notification Permission",
        purpose = "Shows the persistent visible indicator whenever the foreground microphone service is running, with quick Pause and Stop buttons.",
        privacyGuarantee = "Never used for ads or spam. Required on Android 13+ so background listening stays transparent.",
        confirmLabel = "Allow Notifications",
    ),
    CONTACTS(
        title = "Contacts Lookup (Optional)",
        purpose = "Matches spoken names like \"Amma\" or \"Ravi\" before opening Android's pre-filled Phone dialer or SMS composer.",
        privacyGuarantee = "Calling and SMS use zero-permission system apps (ACTION_DIAL / ACTION_SENDTO) so you always review and tap Call/Send yourself. Contacts are never uploaded or stored.",
        confirmLabel = "Allow Contacts",
    ),
    ACCESSIBILITY(
        title = "Accessibility Service Disclosure",
        purpose = "Optional. Used strictly when you explicitly say Back, Home, Recents, Scroll Up/Down, Screenshot, Lock Screen, or type into a focused text box.",
        privacyGuarantee = "Hey Supramani does NOT passively monitor screens, read private messages, capture passwords/OTPs (password fields are blocked), or transmit screen content. You can still use chat, apps, dialer, SMS drafts, Wi-Fi, battery, and alarms without enabling this.",
        confirmLabel = "Open Accessibility Settings",
    ),
}

@Composable
fun PermissionConsentDialog(
    consent: ConsentType,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = SupramaniIcons.Shield,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(30.dp),
            )
        },
        title = {
            Text(
                text = consent.title,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column {
                Text(
                    text = consent.purpose,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = PulseMint.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, PulseMint.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = consent.privacyGuarantee,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("consent_decline_button"),
            ) {
                Text("Not Now")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = VoidObsidian,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("consent_confirm_button"),
            ) {
                Text(consent.confirmLabel)
            }
        },
    )
}
