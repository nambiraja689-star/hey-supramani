package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.app.Activity
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AssistantPhase
import com.example.core.MainTab
import com.example.core.configureAppCheck
import com.example.ui.SupramaniViewModel
import com.example.ui.components.ConsentType
import com.example.ui.components.PermissionConsentDialog
import com.example.ui.components.PinPromptDialog
import com.example.ui.screens.BackgroundScreen
import com.example.ui.screens.ControlsScreen
import com.example.ui.screens.CoreScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ConsoleSurface
import com.example.ui.theme.CyanContainer
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.HeySupramaniTheme
import com.example.ui.theme.MistBlue
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SupramaniIcons
import com.example.ui.theme.VoidObsidian
import com.example.voice.WakeWordService

class MainActivity : ComponentActivity() {

    private val viewModel: SupramaniViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Required: Configure Firebase App Check with launch Intent BEFORE Compose UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        handleWakeLaunchIntent(intent)

        setContent {
            HeySupramaniTheme {
                val preferences by viewModel.preferences.collectAsStateWithLifecycle()

                LaunchedEffect(preferences.keepScreenOnWhileOpen) {
                    if (preferences.keepScreenOnWhileOpen) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }

                HeySupramaniApp(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleWakeLaunchIntent(intent)
    }

    private fun handleWakeLaunchIntent(intent: Intent?) {
        intent ?: return
        val token = intent.getStringExtra(WakeWordService.EXTRA_INTERNAL_TOKEN)
        val isTrustedInternal = !token.isNullOrEmpty() && token == WakeWordService.internalLaunchToken
        val bgCommand = intent.getStringExtra(WakeWordService.EXTRA_BACKGROUND_COMMAND)
        val shouldTrigger = intent.getBooleanExtra(WakeWordService.EXTRA_TRIGGER_LISTEN, false)
        val trailing = intent.getStringExtra(WakeWordService.EXTRA_TRAILING_COMMAND).orEmpty()

        // Always strip internal command extras so they cannot be replayed on recreation.
        intent.removeExtra(WakeWordService.EXTRA_INTERNAL_TOKEN)
        intent.removeExtra(WakeWordService.EXTRA_BACKGROUND_COMMAND)
        intent.removeExtra(WakeWordService.EXTRA_TRIGGER_LISTEN)
        intent.removeExtra(WakeWordService.EXTRA_TRAILING_COMMAND)

        if (!isTrustedInternal) return

        if (!bgCommand.isNullOrBlank()) {
            viewModel.selectTab(MainTab.CORE)
            viewModel.submitUserUtterance(bgCommand)
            return
        }
        if (shouldTrigger) {
            viewModel.selectTab(MainTab.CORE)
            viewModel.onWakeTriggered(trailing)
        }
    }
}

@Composable
private fun HeySupramaniApp(viewModel: SupramaniViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val phase by viewModel.phase.collectAsStateWithLifecycle()
    val rmsAmplitude by viewModel.rmsAmplitude.collectAsStateWithLifecycle()
    val liveTranscript by viewModel.liveTranscript.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val wakeStatus by viewModel.wakeServiceStatus.collectAsStateWithLifecycle()
    val diagnostics by viewModel.diagnostics.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val messages by viewModel.sessionMessages.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()
    val errorBanner by viewModel.errorBanner.collectAsStateWithLifecycle()
    val historyEntries by viewModel.historyEntries.collectAsStateWithLifecycle()
    val permissions by viewModel.permissions.collectAsStateWithLifecycle()
    val deviceTests by viewModel.deviceTests.collectAsStateWithLifecycle()
    val backgroundTests by viewModel.backgroundTests.collectAsStateWithLifecycle()
    val speakerState by viewModel.speakerState.collectAsStateWithLifecycle()
    val enrollmentStatus by viewModel.enrollmentStatus.collectAsStateWithLifecycle()
    val pinDialogMode by viewModel.pinDialogMode.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSystemState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = selectedTab != MainTab.SETTINGS) {
        viewModel.selectTab(MainTab.SETTINGS)
    }

    var pendingConsent by remember { mutableStateOf<PendingConsentRequest?>(null) }

    val moveToBackground: () -> Unit = {
        (context as? Activity)?.moveTaskToBack(true)
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshSystemState()
        if (granted && selectedTab == MainTab.CORE) {
            viewModel.startVoiceListening()
        }
    }
    val micWakeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshSystemState()
        if (granted) {
            viewModel.setBackgroundAssistantEnabled(true)
            moveToBackground()
        }
    }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshSystemState()
    }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshSystemState()
    }

    val openAccessibilitySettings: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    val openBatteryOpt: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.onFailure {
            runCatching {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                context.startActivity(intent)
            }
        }
    }

    val openAppSettings: () -> Unit = {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
            context.startActivity(intent)
        }
    }

    val openDefaultAssistantSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            }
        }
    }

    val handleMicAction = {
        if (phase == AssistantPhase.LISTENING || phase == AssistantPhase.SPEAKING) {
            viewModel.stopActiveVoice()
        } else if (permissions.microphoneGranted) {
            viewModel.startVoiceListening()
        } else {
            pendingConsent = PendingConsentRequest.MIC_LISTEN
        }
    }

    val handleWakeToggle: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setWakeWordEnabled(false)
        } else if (permissions.microphoneGranted) {
            viewModel.setWakeWordEnabled(true)
            moveToBackground()
        } else {
            pendingConsent = PendingConsentRequest.MIC_WAKE
        }
    }

    val handleBackgroundToggle: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setBackgroundAssistantEnabled(false)
        } else if (permissions.microphoneGranted) {
            viewModel.setBackgroundAssistantEnabled(true)
            moveToBackground()
        } else {
            pendingConsent = PendingConsentRequest.MIC_WAKE
        }
    }

    pendingConsent?.let { request ->
        PermissionConsentDialog(
            consent = request.type,
            onDismiss = { pendingConsent = null },
            onConfirm = {
                pendingConsent = null
                when (request) {
                    PendingConsentRequest.MIC_LISTEN -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    PendingConsentRequest.MIC_WAKE -> micWakeLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    PendingConsentRequest.NOTIFICATIONS -> {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                    PendingConsentRequest.CONTACTS -> contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
                    PendingConsentRequest.ACCESSIBILITY -> openAccessibilitySettings()
                }
            },
        )
    }

    pinDialogMode?.let { mode ->
        PinPromptDialog(
            mode = mode,
            errorMessage = pinError,
            onSubmit = viewModel::submitPin,
            onDismiss = viewModel::dismissPinDialog,
        )
    }

    val atmosphericBg = Brush.verticalGradient(
        colors = listOf(
            DeepNavy,
            VoidObsidian,
            VoidObsidian,
            RoyalBlue.copy(alpha = 0.08f),
        ),
    )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(atmosphericBg),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = ConsoleSurface.copy(alpha = 0.96f),
                        modifier = Modifier.navigationBarsPadding(),
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = MistBlue,
                                    unselectedTextColor = MistBlue,
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = ConsoleSurface.copy(alpha = 0.96f),
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = CyanContainer,
                                    unselectedIconColor = MistBlue,
                                    unselectedTextColor = MistBlue,
                                ),
                                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (selectedTab) {
                        MainTab.CORE -> CoreScreen(
                            phase = phase,
                            rmsAmplitude = rmsAmplitude,
                            liveTranscript = liveTranscript,
                            isOnline = isOnline,
                            wakeRunning = wakeRunning,
                            preferences = preferences,
                            messages = messages,
                            pendingConfirmation = pendingConfirmation,
                            errorBanner = errorBanner,
                            onMicClick = handleMicAction,
                            onToggleWake = handleWakeToggle,
                            onSelectLanguage = viewModel::setVoiceLanguage,
                            onSubmitText = { viewModel.submitUserUtterance(it) },
                            onConfirmAction = viewModel::confirmPendingAction,
                            onCancelAction = viewModel::cancelPendingAction,
                            onSelectContact = viewModel::selectDisambiguatedContact,
                            onDismissError = viewModel::clearError,
                        )
                        MainTab.BACKGROUND -> BackgroundScreen(
                            preferences = preferences,
                            diagnostics = diagnostics,
                            permissions = permissions,
                            backgroundTests = backgroundTests,
                            onToggleBackgroundAssistant = handleBackgroundToggle,
                            onToggleWakeWord = handleWakeToggle,
                            onPauseResumeService = viewModel::togglePauseBackgroundService,
                            onStopMicImmediately = viewModel::stopBackgroundMicImmediately,
                            onChangeSensitivity = viewModel::setWakeSensitivity,
                            onSelectTimeout = viewModel::setListeningTimeoutSeconds,
                            onToggleAutoResume = viewModel::setAutoResumeListening,
                            onTogglePreferOffline = viewModel::setPreferOfflineWakeEngine,
                            onRequestMic = { pendingConsent = PendingConsentRequest.MIC_LISTEN },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    pendingConsent = PendingConsentRequest.NOTIFICATIONS
                                }
                            },
                            onRequestBatteryOptimization = openBatteryOpt,
                            onOpenAppSettings = openAppSettings,
                            onMoveToBackground = moveToBackground,
                            onCycleBackgroundTest = viewModel::cycleDeviceTestStatus,
                        )
                        MainTab.CONTROLS -> ControlsScreen(
                            permissions = permissions,
                            wakeServiceRunning = wakeRunning,
                            wakeServiceStatus = wakeStatus,
                            deviceTests = deviceTests,
                            onRequestMicrophone = { pendingConsent = PendingConsentRequest.MIC_LISTEN },
                            onRequestNotifications = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    pendingConsent = PendingConsentRequest.NOTIFICATIONS
                                }
                            },
                            onRequestContacts = { pendingConsent = PendingConsentRequest.CONTACTS },
                            onOpenAccessibilitySettings = { pendingConsent = PendingConsentRequest.ACCESSIBILITY },
                            onRequestBatteryOptimization = openBatteryOpt,
                            onCycleDeviceTest = viewModel::cycleDeviceTestStatus,
                            onRefreshStatus = viewModel::refreshSystemState,
                        )
                        MainTab.HISTORY -> HistoryScreen(
                            entries = historyEntries,
                            onDeleteItem = viewModel::deleteHistoryItem,
                            onClearAll = viewModel::clearAllHistory,
                        )
                        MainTab.SETTINGS -> SettingsScreen(
                            preferences = preferences,
                            diagnostics = diagnostics,
                            permissions = permissions,
                            speakerState = speakerState,
                            enrollmentStatus = enrollmentStatus,
                            wakeServiceRunning = wakeRunning,
                            onToggleWakeWord = handleWakeToggle,
                            onStopImmediately = viewModel::stopBackgroundMicImmediately,
                            onChangeSensitivity = viewModel::setWakeSensitivity,
                            onClearLastError = viewModel::clearLastWakeError,
                            onOpenDefaultAssistantSettings = openDefaultAssistantSettings,
                            onEnrollVoice = {
                                if (permissions.microphoneGranted) {
                                    viewModel.startVoiceEnrollment()
                                } else {
                                    pendingConsent = PendingConsentRequest.MIC_LISTEN
                                }
                            },
                            onTestVoiceMatch = {
                                if (permissions.microphoneGranted) {
                                    viewModel.verifyVoiceSampleNow()
                                } else {
                                    pendingConsent = PendingConsentRequest.MIC_LISTEN
                                }
                            },
                            onSetFallbackPin = viewModel::openSetPinDialog,
                            onClearVoiceProfile = viewModel::clearVoiceProfile,
                            onSelectLanguage = viewModel::setVoiceLanguage,
                            onToggleSpeakResponses = viewModel::setSpeakResponses,
                            onToggleActivationChime = viewModel::setActivationChime,
                            onToggleKeepScreenOn = viewModel::setKeepScreenOn,
                            onToggleSaveHistory = viewModel::setSaveHistoryLocally,
                            onChangeSpeechRate = viewModel::setSpeechRate,
                            onTestVoice = viewModel::testVoicePlayback,
                            onClearSession = viewModel::clearSessionConversation,
                            onClearAllHistory = viewModel::clearAllHistory,
                        )
                    }
                }
            }
        }
    }
}

private enum class PendingConsentRequest(val type: ConsentType) {
    MIC_LISTEN(ConsentType.MICROPHONE),
    MIC_WAKE(ConsentType.MICROPHONE),
    NOTIFICATIONS(ConsentType.NOTIFICATIONS),
    CONTACTS(ConsentType.CONTACTS),
    ACCESSIBILITY(ConsentType.ACCESSIBILITY),
}

private fun tabIcon(tab: MainTab, selected: Boolean) = when (tab) {
    MainTab.CORE -> if (selected) SupramaniIcons.Mic else SupramaniIcons.MicOutlined
    MainTab.BACKGROUND -> SupramaniIcons.Podcasts
    MainTab.CONTROLS -> SupramaniIcons.Tune
    MainTab.HISTORY -> SupramaniIcons.History
    MainTab.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
