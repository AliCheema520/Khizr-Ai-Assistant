package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.model.AiToolId
import com.example.model.KhizrDestination
import com.example.ui.components.KhizrAtmosphereBackground
import com.example.ui.components.KhizrNavigationDrawerContent
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AiToolsScreen
import com.example.ui.screens.BuilderStudioScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.IntegrationsScreen
import com.example.ui.screens.ListeningScreen
import com.example.ui.screens.NotesTodoScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartActionsScreen
import com.example.ui.screens.SmartFeaturesScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.VoiceDashboardScreen
import com.example.ui.screens.WakeWordScreen
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralContainer
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.TelemetrySlate
import kotlinx.coroutines.launch

private data class BottomNavSpec(
    val destination: KhizrDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val primaryBottomNavItems = listOf(
    BottomNavSpec(
        destination = KhizrDestination.DASHBOARD,
        labelRes = R.string.nav_dashboard,
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard
    ),
    BottomNavSpec(
        destination = KhizrDestination.AI_CHAT,
        labelRes = R.string.nav_chat,
        selectedIcon = Icons.AutoMirrored.Filled.Chat,
        unselectedIcon = Icons.AutoMirrored.Outlined.Chat
    ),
    BottomNavSpec(
        destination = KhizrDestination.VOICE_ASSISTANT,
        labelRes = R.string.nav_voice,
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq
    ),
    BottomNavSpec(
        destination = KhizrDestination.AI_TOOLS,
        labelRes = R.string.nav_tools,
        selectedIcon = Icons.Filled.GridView,
        unselectedIcon = Icons.Outlined.GridView
    )
)

sealed interface KhizrLaunchPayload {
    val id: Long
    data class SharedText(override val id: Long, val text: String) : KhizrLaunchPayload
    data class WidgetAction(override val id: Long, val action: String) : KhizrLaunchPayload
    data class ResumeAlwaysActive(override val id: Long) : KhizrLaunchPayload
}

@Composable
fun KhizrApp(
    launchPayload: KhizrLaunchPayload? = null,
    onConsumeLaunchPayload: () -> Unit = {},
    viewModel: KhizrViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    var pendingListenAfterGrant by remember { mutableStateOf(false) }
    var pendingListeningScreen by remember { mutableStateOf(false) }
    var pendingWakeAfterGrant by remember { mutableStateOf(false) }
    var selectedAiToolId by remember { mutableStateOf<AiToolId?>(null) }

    val checkMicPermission: () -> Boolean = {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        viewModel.updateMicPermission(checkMicPermission())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.updateMicPermission(checkMicPermission())
        viewModel.onAppResumed(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.setAlwaysActiveEnabled(true)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.updateMicPermission(isGranted)
        if (isGranted) {
            if (pendingWakeAfterGrant) {
                pendingWakeAfterGrant = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.setAlwaysActiveEnabled(true)
                }
            } else if (pendingListenAfterGrant) {
                val showFullListening = pendingListeningScreen
                pendingListenAfterGrant = false
                pendingListeningScreen = false
                viewModel.startVoiceListening(openListeningScreen = showFullListening)
            }
        } else {
            pendingListenAfterGrant = false
            pendingListeningScreen = false
            pendingWakeAfterGrant = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshSmartTelemetry(context)
    }

    val requestMicAndOptionallyListen: (Boolean, Boolean) -> Unit = { startListeningIfGranted, openListening ->
        if (checkMicPermission()) {
            viewModel.updateMicPermission(true)
            if (startListeningIfGranted) {
                viewModel.onVoiceCorePressed(openListeningScreen = openListening)
            }
        } else {
            pendingListenAfterGrant = startListeningIfGranted
            pendingListeningScreen = openListening
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val handleWakeToggle: (Boolean) -> Unit = { enabled ->
        if (!enabled) {
            viewModel.setAlwaysActiveEnabled(false)
        } else if (!checkMicPermission()) {
            pendingWakeAfterGrant = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setAlwaysActiveEnabled(true)
        }
    }

    val openAndroidAppSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        context.startActivity(intent)
    }

    LaunchedEffect(uiState.errorMessage) {
        val err = uiState.errorMessage
        if (!err.isNullOrBlank()) {
            val isAppCheckError = err.contains("app check", ignoreCase = true)
            val result = snackbarHostState.showSnackbar(
                message = if (isAppCheckError) {
                    "$err Tap Token to copy your phone's debug token for Firebase Console."
                } else {
                    err
                },
                actionLabel = if (isAppCheckError) "Token" else null,
                withDismissAction = true,
                duration = if (isAppCheckError) SnackbarDuration.Long else SnackbarDuration.Short
            )
            viewModel.clearError()
            if (result == SnackbarResult.ActionPerformed && isAppCheckError) {
                selectedAiToolId = null
                viewModel.navigateTo(KhizrDestination.INTEGRATIONS)
            }
        }
    }

    LaunchedEffect(launchPayload?.id) {
        val payload = launchPayload ?: return@LaunchedEffect
        when (payload) {
            is KhizrLaunchPayload.SharedText -> viewModel.handleSharedIncomingText(payload.text)
            is KhizrLaunchPayload.WidgetAction -> viewModel.handleWidgetLaunchAction(payload.action)
            is KhizrLaunchPayload.ResumeAlwaysActive -> {
                handleWakeToggle(true)
                viewModel.navigateTo(KhizrDestination.WAKE_WORD)
            }
        }
        onConsumeLaunchPayload()
    }

    val isFullScreenOverlay = uiState.currentDestination == KhizrDestination.SPLASH ||
        uiState.currentDestination == KhizrDestination.LISTENING

    if (uiState.currentDestination == KhizrDestination.SPLASH) {
        SplashScreen(onFinished = viewModel::completeSplash)
        return
    }

    uiState.automationState.pendingConfirmationStep?.let { pendingStep ->
        AlertDialog(
            onDismissRequest = { viewModel.resolveAutomationConfirmation(false) },
            containerColor = DeepNavy,
            titleContentColor = BrightGold,
            textContentColor = BrushedSilver,
            title = { Text("Confirm Assistant Action") },
            text = {
                Text(
                    "KHIZR paused before performing:\n\"${pendingStep.description}\"\n\nDo you approve continuing?"
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.resolveAutomationConfirmation(true) },
                    colors = ButtonDefaults.buttonColors(containerColor = PulseEmerald, contentColor = ObsidianVoid)
                ) {
                    Text("Approve Step")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.resolveAutomationConfirmation(false) }) {
                    Text("Stop Task", color = AlertCoral)
                }
            }
        )
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isFullScreenOverlay,
        drawerContent = {
            KhizrNavigationDrawerContent(
                uiState = uiState,
                onNavigate = { dest ->
                    coroutineScope.launch { drawerState.close() }
                    selectedAiToolId = null
                    viewModel.navigateTo(dest)
                },
                onToggleWakeWord = handleWakeToggle
            )
        }
    ) {
        KhizrAtmosphereBackground {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp && !isFullScreenOverlay

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = {
                        SnackbarHost(hostState = snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = AlertCoralContainer,
                                contentColor = FrostWhite,
                                actionColor = IceCyan
                            )
                        }
                    },
                    bottomBar = {
                        if (!isFullScreenOverlay && !useNavigationRail) {
                            NavigationBar(
                                containerColor = DeepNavy.copy(alpha = 0.96f),
                                contentColor = IceCyan,
                                windowInsets = WindowInsets.navigationBars,
                                tonalElevation = 0.dp
                            ) {
                                primaryBottomNavItems.forEach { item ->
                                    val selected = uiState.currentDestination == item.destination
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            selectedAiToolId = null
                                            viewModel.navigateTo(item.destination)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = stringResource(item.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(item.labelRes),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = ObsidianVoid,
                                            selectedTextColor = BrightGold,
                                            indicatorColor = ElectricCyan,
                                            unselectedIconColor = TelemetrySlate,
                                            unselectedTextColor = TelemetrySlate
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${item.destination.route}")
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavigationRail) {
                            NavigationRail(
                                containerColor = DeepNavy.copy(alpha = 0.92f),
                                contentColor = IceCyan,
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .statusBarsPadding()
                            ) {
                                Spacer(modifier = Modifier.height(16.dp))
                                primaryBottomNavItems.forEach { item ->
                                    val selected = uiState.currentDestination == item.destination
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = {
                                            selectedAiToolId = null
                                            viewModel.navigateTo(item.destination)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = stringResource(item.labelRes)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(item.labelRes),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = ObsidianVoid,
                                            selectedTextColor = BrightGold,
                                            indicatorColor = ElectricCyan,
                                            unselectedIconColor = TelemetrySlate,
                                            unselectedTextColor = TelemetrySlate
                                        ),
                                        modifier = Modifier.testTag("nav_rail_${item.destination.route}")
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Crossfade(
                                targetState = uiState.currentDestination,
                                label = "khizr_destination_crossfade"
                            ) { destination ->
                                when (destination) {
                                    KhizrDestination.SPLASH -> Unit

                                    KhizrDestination.DASHBOARD -> DashboardScreen(
                                        uiState = uiState,
                                        onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                                        onOpenNotificationsOrIntegrations = {
                                            viewModel.navigateTo(KhizrDestination.INTEGRATIONS)
                                        },
                                        onCentralMicClick = { requestMicAndOptionallyListen(true, true) },
                                        onHeyKhizrClick = { requestMicAndOptionallyListen(true, true) },
                                        onSelectLanguage = viewModel::setLanguageMode,
                                        onNavigate = { target ->
                                            selectedAiToolId = null
                                            viewModel.navigateTo(target)
                                        },
                                        onOpenQuickTool = { toolId ->
                                            selectedAiToolId = toolId
                                            viewModel.navigateTo(KhizrDestination.AI_TOOLS)
                                        },
                                        onSelectDisambiguationApp = viewModel::selectDisambiguationApp,
                                        onStopAutomation = viewModel::stopAutomationImmediately,
                                        onConfirmAutomationStep = viewModel::resolveAutomationConfirmation
                                    )

                                    KhizrDestination.AI_CHAT -> ChatScreen(
                                        uiState = uiState,
                                        onSendMessage = { text -> viewModel.sendMessage(text) },
                                        onMicClick = { requestMicAndOptionallyListen(true, false) },
                                        onSelectLanguage = viewModel::setLanguageMode,
                                        onNewSession = viewModel::startNewSession,
                                        onSpeakMessage = viewModel::speakMessage,
                                        onStopSpeaking = viewModel::stopSpeaking,
                                        onGenerateImageInChat = { prompt ->
                                            viewModel.generateAiImage(prompt, saveToChat = true)
                                        },
                                        onPickPhotoUri = viewModel::loadPickedPhoto,
                                        onEditPhotoInChat = { instruction ->
                                            viewModel.editPickedPhoto(instruction, saveToChat = true)
                                        },
                                        onAttachVisionPhotoUri = viewModel::attachVisionPhoto,
                                        onAttachVideoUri = viewModel::attachVideoUri,
                                        onAttachDocumentUri = viewModel::attachDocumentUri,
                                        onClearAttachment = viewModel::clearAttachment,
                                        onClearVisionPhoto = viewModel::clearVisionPhoto,
                                        onAskAboutAttachedPhoto = { q -> viewModel.askAboutAttachedPhoto(q) },
                                        onAnalyzeAttachment = { q -> viewModel.analyzePendingAttachment(q) },
                                        onRunSharedTextAction = viewModel::runSharedTextAction,
                                        onSaveSharedTextAsNote = viewModel::saveSharedTextAsNote,
                                        onDismissSharedText = viewModel::dismissSharedIncomingText,
                                        onOpenVoiceAssistant = {
                                            viewModel.navigateTo(KhizrDestination.VOICE_ASSISTANT)
                                        },
                                        onSelectDisambiguationApp = viewModel::selectDisambiguationApp,
                                        onStopAutomation = viewModel::stopAutomationImmediately,
                                        onConfirmAutomationStep = viewModel::resolveAutomationConfirmation,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.VOICE_ASSISTANT -> VoiceDashboardScreen(
                                        uiState = uiState,
                                        onCentralMicClick = { requestMicAndOptionallyListen(true, false) },
                                        onRequestMicPermission = { requestMicAndOptionallyListen(false, false) },
                                        onSelectLanguage = viewModel::setLanguageMode,
                                        onQuickPromptClick = { prompt -> viewModel.sendMessage(prompt) },
                                        onOpenChat = { viewModel.navigateTo(KhizrDestination.AI_CHAT) },
                                        onOpenHistory = { viewModel.navigateTo(KhizrDestination.HISTORY) },
                                        onOpenVoiceSettings = { viewModel.navigateTo(KhizrDestination.VOICE_SETTINGS) },
                                        onNewSession = viewModel::startNewSession,
                                        onSpeakText = viewModel::speakMessage,
                                        onStopSpeaking = viewModel::stopSpeaking,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.LISTENING -> ListeningScreen(
                                        uiState = uiState,
                                        onFinishListening = { viewModel.onVoiceCorePressed(openListeningScreen = false) },
                                        onCancelListening = { viewModel.cancelVoiceInteraction() }
                                    )

                                    KhizrDestination.AI_TOOLS -> AiToolsScreen(
                                        uiState = uiState,
                                        initialSelectedTool = selectedAiToolId,
                                        onGenerateImage = viewModel::generateAiImage,
                                        onPickPhotoUri = viewModel::loadPickedPhoto,
                                        onClearPickedPhoto = viewModel::clearPickedPhoto,
                                        onEditPickedPhoto = viewModel::editPickedPhoto,
                                        onAskVisionPhoto = { question ->
                                            viewModel.askAboutAttachedPhoto(question)
                                            viewModel.navigateTo(KhizrDestination.AI_CHAT)
                                        },
                                        onAttachVideoAndOpenChat = { uri ->
                                            viewModel.attachVideoUri(uri)
                                            viewModel.navigateTo(KhizrDestination.AI_CHAT)
                                        },
                                        onAttachDocumentAndOpenChat = { uri ->
                                            viewModel.attachDocumentUri(uri)
                                            viewModel.navigateTo(KhizrDestination.AI_CHAT)
                                        },
                                        onSpeakText = viewModel::speakMessage,
                                        onStopSpeaking = viewModel::stopSpeaking,
                                        onNavigate = { target -> viewModel.navigateTo(target) },
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.VOICE_SETTINGS -> SettingsScreen(
                                        uiState = uiState,
                                        onSelectLanguage = viewModel::setLanguageMode,
                                        onSelectVoiceEngine = viewModel::setVoiceInputEngine,
                                        onSelectResponseStyle = viewModel::setResponseStyle,
                                        onToggleAutoSpeak = viewModel::setAutoSpeak,
                                        onVoicePitchChange = viewModel::setVoicePitch,
                                        onVoiceRateChange = viewModel::setVoiceRate,
                                        onTestVoice = viewModel::testVoice,
                                        onStopVoice = viewModel::stopSpeaking,
                                        onBackToVoice = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.WAKE_WORD -> WakeWordScreen(
                                        uiState = uiState,
                                        onToggleAlwaysActive = handleWakeToggle,
                                        onToggleGreeting = viewModel::setAlwaysActiveGreetingEnabled,
                                        onPauseAlwaysActive = viewModel::pauseAlwaysActive,
                                        onResumeAlwaysActive = viewModel::resumeAlwaysActive,
                                        onStopAlwaysActive = viewModel::stopAlwaysActive,
                                        onRequestMicPermission = { requestMicAndOptionallyListen(false, false) },
                                        onTestManualListening = { requestMicAndOptionallyListen(true, true) },
                                        onOpenAppSettings = openAndroidAppSettings,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.SMART_FEATURES -> SmartFeaturesScreen(
                                        uiState = uiState,
                                        onRefreshTelemetry = { viewModel.refreshSmartTelemetry(context) },
                                        onRequestLocationPermission = {
                                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        },
                                        onNavigate = { target -> viewModel.navigateTo(target) },
                                        onNotify = { msg ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.SMART_ACTIONS -> SmartActionsScreen(
                                        uiState = uiState,
                                        onRefreshTelemetry = { viewModel.refreshSmartTelemetry(context) },
                                        onMediaVolumeChange = { pct -> viewModel.setMediaVolume(context, pct) },
                                        onRingVolumeChange = { pct -> viewModel.setRingVolume(context, pct) },
                                        onBrightnessChange = { pct -> viewModel.setScreenBrightness(context, pct) },
                                        onToggleTorch = { enable -> viewModel.toggleFlashlight(context, enable) },
                                        onToggleDnd = { enable -> viewModel.setDoNotDisturb(context, enable) },
                                        onLaunchApp = { app -> viewModel.launchInstalledApp(context, app) },
                                        onOpenAppSettings = openAndroidAppSettings,
                                        onRunAutomationCommand = { cmd -> viewModel.sendMessage(cmd) },
                                        onStopAutomation = viewModel::stopAutomationImmediately,
                                        onConfirmAutomationStep = viewModel::resolveAutomationConfirmation,
                                        onNotify = { msg ->
                                            coroutineScope.launch { snackbarHostState.showSnackbar(msg) }
                                        },
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.INTEGRATIONS -> IntegrationsScreen(
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.PRIVACY_SECURITY -> PrivacySecurityScreen(
                                        uiState = uiState,
                                        onUpdateUserName = viewModel::setUserName,
                                        onRequestMicPermission = { requestMicAndOptionallyListen(false, false) },
                                        onOpenWakeWordSettings = { viewModel.navigateTo(KhizrDestination.WAKE_WORD) },
                                        onOpenAppSettings = openAndroidAppSettings,
                                        onOpenHistory = { viewModel.navigateTo(KhizrDestination.HISTORY) },
                                        onClearAllHistory = viewModel::clearAllHistory,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.ABOUT -> AboutScreen(
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.NOTES -> NotesTodoScreen(
                                        uiState = uiState,
                                        onAddNoteOrTodo = viewModel::addNoteOrTodo,
                                        onToggleTodoDone = viewModel::toggleNoteDone,
                                        onDeleteNote = viewModel::deleteNote,
                                        onClearCompletedTodos = viewModel::clearCompletedTodos,
                                        onSpeakText = viewModel::speakMessage,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.HISTORY -> HistoryScreen(
                                        uiState = uiState,
                                        onOpenSession = { id -> viewModel.openSession(id, navigateToChat = true) },
                                        onDeleteSession = viewModel::deleteSession,
                                        onClearAll = viewModel::clearAllHistory,
                                        onStartChat = { viewModel.navigateTo(KhizrDestination.AI_CHAT) },
                                        onBackToVoice = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.BUILDER_STUDIO -> BuilderStudioScreen(
                                        uiState = uiState,
                                        onSelectTarget = viewModel::selectBuilderTarget,
                                        onPromptChange = viewModel::updateBuilderPrompt,
                                        onGenerate = viewModel::generateBuilderProject,
                                        onStopGenerating = viewModel::stopBuilderGeneration,
                                        onClearProject = viewModel::clearBuilderProject,
                                        onSaveToNotes = {
                                            viewModel.saveBuilderProjectToNotes {
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Saved project code to Notes")
                                                }
                                            }
                                        },
                                        onBack = { viewModel.navigateBack() }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
