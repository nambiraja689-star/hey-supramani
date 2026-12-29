package com.example.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.VoidObsidian

enum class PinDialogMode {
    SET_NEW_PIN,
    VERIFY_FOR_ACTION,
}

@Composable
fun PinPromptDialog(
    mode: PinDialogMode,
    errorMessage: String? = null,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pinInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val title = when (mode) {
        PinDialogMode.SET_NEW_PIN -> "Set Fallback PIN (4–6 Digits)"
        PinDialogMode.VERIFY_FOR_ACTION -> "Voice Check Unsure — Enter PIN"
    }
    val subtitle = when (mode) {
        PinDialogMode.SET_NEW_PIN -> "Stored locally as a salted SHA-256 hash. Used when voice matching is unsure or in noisy rooms."
        PinDialogMode.VERIFY_FOR_ACTION -> "Hey Supramani could not verify your voice with high confidence. Enter your fallback PIN to continue."
    }
    val confirmLabel = when (mode) {
        PinDialogMode.SET_NEW_PIN -> "Save PIN"
        PinDialogMode.VERIFY_FOR_ACTION -> "Verify & Continue"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(28.dp),
            )
        },
        title = { Text(title, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { raw ->
                        val digits = raw.filter { it.isDigit() }.take(6)
                        pinInput = digits
                        localError = null
                    },
                    label = { Text("4–6 digit PIN") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_prompt_input"),
                )
                val shownError = localError ?: errorMessage
                if (!shownError.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = shownError,
                        style = MaterialTheme.typography.labelSmall,
                        color = AlertCoral,
                    )
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pinInput.length !in 4..6) {
                        localError = "Enter 4 to 6 digits."
                    } else {
                        onSubmit(pinInput)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = VoidObsidian,
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("pin_prompt_submit"),
            ) {
                Text(confirmLabel)
            }
        },
    )
}
