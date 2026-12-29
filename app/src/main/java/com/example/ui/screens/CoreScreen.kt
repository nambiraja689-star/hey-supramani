package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import com.example.ui.theme.SupramaniIcons
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.AssistantPhase
import com.example.core.AssistantPreferences
import com.example.core.ChatMessage
import com.example.core.ContactMatch
import com.example.core.PendingConfirmation
import com.example.core.VoiceLanguage
import com.example.ui.components.ConfirmationCard
import com.example.ui.components.WaveformOrb
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.CautionAmber
import com.example.ui.theme.CoralContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.PulseMint
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SpeakingAura

@Composable
fun CoreScreen(
    phase: AssistantPhase,
    rmsAmplitude: Float,
    liveTranscript: String,
    isOnline: Boolean,
    wakeRunning: Boolean,
    preferences: AssistantPreferences,
    messages: List<ChatMessage>,
    pendingConfirmation: PendingConfirmation?,
    errorBanner: String?,
    onMicClick: () -> Unit,
    onToggleWake: (Boolean) -> Unit,
    onSelectLanguage: (VoiceLanguage) -> Unit,
    onSubmitText: (String) -> Unit,
    onConfirmAction: () -> Unit,
    onCancelAction: () -> Unit,
    onSelectContact: (ContactMatch) -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var commandInput by rememberSaveable { mutableStateOf("") }
    val scrollState = rememberScrollState()

    val quickPrompts = listOf(
        "Hey Supramani, enna panra?",
        "YouTube open pannu",
        "Battery evlo irukku?",
        "Wi-Fi settings open pannu",
        "Amma-ku call pannu",
        "Indha text type pannu",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top Command Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.brand_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.brand_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                // Online / Offline pill
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isOnline) PulseMint.copy(alpha = 0.55f) else AlertCoral.copy(alpha = 0.55f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isOnline) SupramaniIcons.Wifi else SupramaniIcons.WifiOff,
                            contentDescription = if (isOnline) "Online" else "Offline",
                            tint = if (isOnline) PulseMint else AlertCoral,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isOnline) stringResource(R.string.status_online) else stringResource(R.string.status_offline),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) PulseMint else AlertCoral,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Wake-word status toggle strip
            Surface(
                onClick = { onToggleWake(!wakeRunning) },
                shape = RoundedCornerShape(16.dp),
                color = if (wakeRunning) {
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                border = BorderStroke(
                    1.dp,
                    if (wakeRunning) ElectricCyan.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("wake_status_toggle"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (wakeRunning) SupramaniIcons.Hearing else SupramaniIcons.HearingDisabled,
                            contentDescription = "Wake word engine",
                            tint = if (wakeRunning) ElectricCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (wakeRunning) "Wake Phrase: ACTIVE" else "Wake Phrase: OFF",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (wakeRunning) ElectricCyan else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (wakeRunning) {
                                    "Listening locally for \"Hey Supramani\" (foreground service)"
                                } else {
                                    "Tap to enable local \"Hey Supramani\" wake session"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (wakeRunning) PulseMint else MaterialTheme.colorScheme.outline),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Animated Central Blue & Cyan Circular Waveform Orb
            WaveformOrb(
                phase = phase,
                rmsAmplitude = rmsAmplitude,
                onMicClick = onMicClick,
                modifier = Modifier
                    .fillMaxWidth(0.72f)
                    .widthIn(max = 260.dp),
            )

            // Phase telemetry label
            val phaseLabel = when (phase) {
                AssistantPhase.IDLE -> stringResource(R.string.status_idle)
                AssistantPhase.WAKE_LISTENING -> stringResource(R.string.status_wake_listening)
                AssistantPhase.LISTENING -> stringResource(R.string.status_listening)
                AssistantPhase.THINKING -> stringResource(R.string.status_thinking)
                AssistantPhase.SPEAKING -> stringResource(R.string.status_speaking)
                AssistantPhase.AWAITING_CONFIRMATION -> stringResource(R.string.status_confirm)
                AssistantPhase.ERROR -> stringResource(R.string.status_error)
            }
            val phaseColor = when (phase) {
                AssistantPhase.LISTENING, AssistantPhase.WAKE_LISTENING -> ElectricCyan
                AssistantPhase.SPEAKING -> PulseMint
                AssistantPhase.THINKING -> SpeakingAura
                AssistantPhase.AWAITING_CONFIRMATION -> CautionAmber
                AssistantPhase.ERROR -> AlertCoral
                AssistantPhase.IDLE -> RoyalBlue
            }

            Text(
                text = phaseLabel,
                style = MaterialTheme.typography.titleSmall,
                color = phaseColor,
            )

            if (liveTranscript.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "\"$liveTranscript\"",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Voice Language Selector Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            ) {
                VoiceLanguage.entries.forEach { lang ->
                    val selected = preferences.voiceLanguage == lang
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectLanguage(lang) },
                        label = {
                            Text(
                                text = lang.nativeLabel,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = ElectricCyan,
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = ElectricCyan,
                            borderColor = MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("lang_chip_${lang.name.lowercase()}"),
                    )
                }
            }

            // Error Alert Banner
            AnimatedVisibility(visible = errorBanner != null, enter = fadeIn(), exit = fadeOut()) {
                errorBanner?.let { msg ->
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = CoralContainer.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(onClick = onDismissError) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = AlertCoral,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Pending Confirmation Gate Card
            AnimatedVisibility(visible = pendingConfirmation != null, enter = fadeIn(), exit = fadeOut()) {
                pendingConfirmation?.let { pending ->
                    Column {
                        Spacer(modifier = Modifier.height(12.dp))
                        ConfirmationCard(
                            confirmation = pending,
                            onConfirm = onConfirmAction,
                            onCancel = onCancelAction,
                            onSelectContact = onSelectContact,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Recent conversation bubbles (last 3 turns in cockpit)
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                messages.takeLast(4).forEach { msg ->
                    ConversationBubble(message = msg)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Quick natural-language chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickPrompts.forEach { sample ->
                    AssistChip(
                        onClick = { onSubmitText(sample) },
                        label = {
                            Text(
                                text = sample,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Type fallback command input bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = commandInput,
                    onValueChange = { commandInput = it },
                    placeholder = {
                        Text(
                            text = "Type a Tamil / Tanglish / English command...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (commandInput.isNotBlank()) {
                                onSubmitText(commandInput)
                                commandInput = ""
                            }
                        },
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("command_input_field"),
                )
                Surface(
                    shape = CircleShape,
                    color = ElectricCyan.copy(alpha = if (commandInput.isNotBlank()) 1f else 0.35f),
                    modifier = Modifier.size(48.dp),
                ) {
                    IconButton(
                        onClick = {
                            if (commandInput.isNotBlank()) {
                                onSubmitText(commandInput)
                                commandInput = ""
                            }
                        },
                        enabled = commandInput.isNotBlank(),
                        modifier = Modifier.testTag("send_command_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.cd_send_command),
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ConversationBubble(message: ChatMessage) {
    val alignment = if (message.isUser) Alignment.CenterEnd else Alignment.CenterStart
    val shape = if (message.isUser) {
        RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp)
    } else {
        RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
    }
    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = alignment) {
        Surface(
            shape = shape,
            color = if (message.isUser) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                width = 1.dp,
                brush = if (message.isUser) {
                    Brush.linearGradient(listOf(RoyalBlue.copy(alpha = 0.6f), ElectricCyan.copy(alpha = 0.35f)))
                } else {
                    Brush.linearGradient(listOf(ElectricCyan.copy(alpha = 0.45f), RoyalBlue.copy(alpha = 0.2f)))
                },
            ),
            modifier = Modifier.widthIn(max = 320.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (message.isUser) "YOU" else "SUPRAMANI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (message.isUser) SpeakingAura else ElectricCyan,
                    )
                    message.actionLabel?.let { label ->
                        Text(
                            text = "• $label",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}
