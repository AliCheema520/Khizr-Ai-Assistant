package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.authStateFlow
import com.example.model.AiToolId
import com.example.model.KhizrDestination
import com.example.ui.components.KhizrAtmosphereBackground
import com.example.ui.components.KhizrNavigationDrawerContent
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AiToolsScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BuilderStudioScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.IntegrationsScreen
import com.example.ui.screens.ListeningScreen
import com.example.ui.screens.NotesTodoScreen
import com.example.ui.screens.PrivacySecurityScreen
import com.example.ui.screens.ProfileSetupEditScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SmartActionsScreen
import com.example.ui.screens.SmartFeaturesScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.SubscriptionScreen
import com.example.ui.screens.ThemeCustomizerScreen
import com.example.ui.screens.VoiceDashboardScreen
import com.example.live.KhizrAccessibilityStore
import com.example.live.KhizrFloatingOverlayController
import com.example.live.KhizrFloatingPresenceService
import com.example.live.KhizrLiveInteractionCoordinator
import com.example.live.KhizrPresenceActions
import com.example.live.KhizrPresencePalette
import com.example.live.KhizrPresenceStateManager
import com.example.live.LiveInputMode
import com.example.live.LiveSessionPhase
import com.example.smart.AppMatchResolution
import com.example.smart.AutomationStepStatus
import com.example.smart.KhizrAppCommandEngine
import com.example.smart.KhizrSmartActionsHelper
import com.example.ui.components.KhizrInAppPresenceOverlay
import com.example.ui.screens.LiveInteractionScreen
import com.example.ui.screens.WakeWordScreen
import com.example.ui.screens.WeatherDashboardScreen
import com.example.ui.theme.KhizrTheme
import com.example.vision.KhizrScreenCaptureManager
import com.example.voice.KhizrNotificationReaderService
import com.example.voice.KhizrNotificationStore
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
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
    onConsumeLaunchPayload: () -> Unit = {}
) {
    var splashCompleted by rememberSaveable { mutableStateOf(false) }
    val authFlow = remember { Firebase.auth.authStateFlow() }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)
    var confirmedUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    LaunchedEffect(currentUser) {
        confirmedUser = currentUser
    }

    if (!splashCompleted) {
        SplashScreen(onFinished = { splashCompleted = true })
        return
    }

    val signedInUser = currentUser ?: confirmedUser
    if (signedInUser == null) {
        AuthScreen(
            onAuthenticated = {
                // Only advance once Firebase itself confirms a non-null authenticated user.
                confirmedUser = Firebase.auth.currentUser
            }
        )
        return
    }

    key(signedInUser.uid) {
        val factory = remember(signedInUser.uid) {
            viewModelFactory {
                initializer {
                    val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]) as Application
                    KhizrViewModel(app, signedInUser.uid)
                }
            }
        }
        val scopedViewModel: KhizrViewModel = viewModel(
            key = "khizr_vm_${signedInUser.uid}",
            factory = factory
        )
        KhizrAuthenticatedAppContent(
            currentUser = signedInUser,
            launchPayload = launchPayload,
            onConsumeLaunchPayload = onConsumeLaunchPayload,
            viewModel = scopedViewModel
        )
    }
}

@Composable
private fun KhizrAuthenticatedAppContent(
    currentUser: FirebaseUser,
    launchPayload: KhizrLaunchPayload?,
    onConsumeLaunchPayload: () -> Unit,
    viewModel: KhizrViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()

    var pendingListenAfterGrant by remember { mutableStateOf(false) }
    var pendingListeningScreen by remember { mutableStateOf(false) }
    var pendingWakeAfterGrant by remember { mutableStateOf(false) }
    var selectedAiToolId by remember { mutableStateOf<AiToolId?>(null) }
    var liveVoiceArmed by remember { mutableStateOf(false) }
    var lastForwardedLiveUtterance by remember { mutableStateOf("") }

    val latestInstalledApps by rememberUpdatedState(uiState.installedApps)
    val latestPreferences by rememberUpdatedState(uiState.preferences)
    val latestIsOnline by rememberUpdatedState(uiState.isOnline)
    val liveCoordinator = remember(context) {
        KhizrLiveInteractionCoordinator(
            context = context.applicationContext,
            onSpeakReply = { text -> viewModel.speakMessage(text) },
            onStopSpeech = { viewModel.stopSpeaking() },
            onOpenAppByName = { appName ->
                when (val match = KhizrAppCommandEngine.resolveAppMatch(appName, latestInstalledApps)) {
                    is AppMatchResolution.ExactMatch ->
                        KhizrSmartActionsHelper.launchApp(context, match.app.packageName).isSuccess
                    else -> false
                }
            },
            onExecuteTaskCommand = { cmd ->
                viewModel.sendMessage(cmd, fromVoice = true)
                true
            }
        )
    }
    val liveState by liveCoordinator.state.collectAsStateWithLifecycle()
    val livePreviewBitmap by liveCoordinator.latestFramePreview.collectAsStateWithLifecycle()
    val presenceSnapshot by KhizrPresenceStateManager.snapshot.collectAsStateWithLifecycle()

    DisposableEffect(liveCoordinator) {
        KhizrPresenceStateManager.bindActions(
            KhizrPresenceActions(
                onPause = {
                    liveCoordinator.pauseSession()
                    viewModel.pauseContinuousVoiceMode()
                },
                onResume = {
                    liveCoordinator.resumeSession()
                    if (liveCoordinator.state.value.inputMode == LiveInputMode.VOICE &&
                        !liveCoordinator.state.value.isMuted
                    ) {
                        viewModel.resumeContinuousVoiceMode()
                    }
                },
                onStopSession = {
                    liveVoiceArmed = false
                    viewModel.stopSpeaking()
                    viewModel.stopAutomationImmediately()
                    viewModel.stopContinuousVoiceMode()
                    liveCoordinator.stopAllNow(stopScreenCaptureToo = true)
                    KhizrFloatingPresenceService.stop(context)
                },
                onManualControl = {
                    liveVoiceArmed = false
                    viewModel.stopSpeaking()
                    viewModel.stopAutomationImmediately()
                    liveCoordinator.takeManualControl()
                },
                onToggleMute = {
                    liveCoordinator.toggleMute()
                },
                onRetry = {
                    liveCoordinator.retryLastInstruction()
                },
                onOpenApp = {
                    val bringToFront = Intent(context, com.example.MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                    }
                    runCatching { context.startActivity(bringToFront) }
                    viewModel.navigateTo(KhizrDestination.LIVE_INTERACTION)
                },
                onVoiceTalk = {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.updateMicPermission(hasMic)
                    if (hasMic) {
                        viewModel.onVoiceCorePressed(openListeningScreen = false)
                    } else {
                        val bringToFront = Intent(context, com.example.MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { context.startActivity(bringToFront) }
                    }
                },
                onInterruptVoice = {
                    val hasMic = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    viewModel.updateMicPermission(hasMic)
                    if (hasMic) {
                        viewModel.interruptAndStartVoiceListening()
                    } else {
                        val bringToFront = Intent(context, com.example.MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
                        }
                        runCatching { context.startActivity(bringToFront) }
                    }
                }
            )
        )
        onDispose {
            KhizrPresenceStateManager.clearActions()
            KhizrFloatingPresenceService.stop(context)
            liveCoordinator.dispose()
        }
    }

    val checkMicPermission: () -> Boolean = {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        viewModel.updateMicPermission(checkMicPermission())
        viewModel.refreshPrivacyPermissionStates(context)
        liveCoordinator.refreshPermissions()
    }
    LaunchedEffect(uiState.screenCaptureState.isSessionActive, liveState.phase) {
        if (uiState.screenCaptureState.isSessionActive &&
            liveState.phase == LiveSessionPhase.REQUESTING_PERMISSION
        ) {
            liveCoordinator.onScreenCaptureReady()
        } else {
            liveCoordinator.refreshPermissions()
        }
    }
    LaunchedEffect(uiState.lastUserUtterance, liveVoiceArmed) {
        val spoken = uiState.lastUserUtterance.trim()
        if (liveVoiceArmed && spoken.isNotEmpty() && spoken != lastForwardedLiveUtterance &&
            uiState.currentDestination == KhizrDestination.LIVE_INTERACTION
        ) {
            lastForwardedLiveUtterance = spoken
            liveVoiceArmed = false
            liveCoordinator.submitLiveInstruction(
                instruction = spoken,
                languageMode = uiState.preferences.languageMode,
                responseStyle = uiState.preferences.responseStyle,
                userDisplayName = uiState.preferences.userName,
                isOnline = uiState.isOnline,
                autoSpeak = uiState.preferences.autoSpeak
            )
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.updateMicPermission(checkMicPermission())
        viewModel.refreshPrivacyPermissionStates(context)
        liveCoordinator.refreshPermissions()
        viewModel.onAppResumed(context)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (!isGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            viewModel.notifyNotificationPermissionMissing()
        }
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

    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPrivacyPermissionStates(context)
        if (granted) {
            viewModel.retryAfterContactsPermissionGranted()
        } else {
            viewModel.dismissContactsPermissionPrompt()
        }
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        viewModel.startScreenCaptureFromConsent(context, res.resultCode, res.data)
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

    val profileCompleted = uiState.activeProfile?.profileCompleted ?: uiState.preferences.profileCompleted

    LaunchedEffect(launchPayload?.id, uiState.isProfileLoading, profileCompleted) {
        if (uiState.isProfileLoading || !profileCompleted) return@LaunchedEffect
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

    val themeSpec = uiState.resolvedThemeSpec

    // Single Source of Truth: publish synchronized hardware/AI/TaskEngine/TTS/theme state
    LaunchedEffect(
        liveState,
        uiState.isListening,
        uiState.rmsLevel,
        uiState.isTranscribing,
        uiState.isGenerating,
        uiState.isSpeaking,
        uiState.isPreparingSpeech,
        uiState.screenCaptureState,
        uiState.automationState,
        uiState.activeControlTask,
        uiState.hasMicPermission,
        uiState.errorMessage,
        uiState.lastUserUtterance,
        uiState.streamingReply,
        themeSpec
    ) {
        val auto = uiState.automationState
        val completedSteps = auto.steps.count { it.status == AutomationStepStatus.COMPLETED }
        KhizrPresenceStateManager.publish(
            liveState = liveState,
            isMicListening = uiState.isListening,
            rmsLevel = uiState.rmsLevel,
            isTranscribing = uiState.isTranscribing,
            isGenerating = uiState.isGenerating,
            isSpeaking = uiState.isSpeaking,
            isPreparingSpeech = uiState.isPreparingSpeech,
            isScreenCaptureActive = uiState.screenCaptureState.isSessionActive,
            isCapturingFrame = uiState.screenCaptureState.isCapturingFrame,
            isAutomationRunning = auto.isRunning,
            automationGoal = auto.currentGoal,
            automationStatusNote = auto.statusNote,
            automationCompletedSteps = completedSteps,
            automationTotalSteps = auto.steps.size,
            activeControlTask = uiState.activeControlTask,
            hasMicPermission = uiState.hasMicPermission,
            assistantError = uiState.errorMessage,
            palette = KhizrPresencePalette.fromThemeSpec(themeSpec),
            lastUtterancePreview = uiState.lastUserUtterance,
            replyPreview = uiState.streamingReply
        )
    }

    LaunchedEffect(presenceSnapshot) {
        KhizrFloatingPresenceService.sync(context, presenceSnapshot)
    }

    val activity = context as? ComponentActivity
    DisposableEffect(activity, themeSpec.isLight) {
        activity?.enableEdgeToEdge(
            statusBarStyle = if (themeSpec.isLight) {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            },
            navigationBarStyle = if (themeSpec.isLight) {
                SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            } else {
                SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            }
        )
        onDispose {}
    }

    KhizrTheme(themeSpec = themeSpec) {
        // Loading user profile from Firestore right after Google Sign-In
        if (uiState.isProfileLoading && uiState.activeProfile == null) {
            KhizrAtmosphereBackground(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = themeSpec.secondaryAccent)
                        Text(
                            text = "Restoring your KHIZR profile…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = themeSpec.textPrimary
                        )
                    }
                }
            }
            return@KhizrTheme
        }

        // First-time profile setup gate for newly registered accounts
        if (!profileCompleted) {
            ProfileSetupEditScreen(
                isFirstTimeSetup = true,
                accountEmail = currentUser.email,
                suggestedFullName = currentUser.displayName,
                suggestedPhotoUrl = currentUser.photoUrl?.toString(),
                uiState = uiState,
                onSaveProfile = { fullName, displayName, photoData, clearPhoto, lang, voice ->
                    viewModel.saveUserProfile(
                        fullName = fullName,
                        preferredDisplayName = displayName,
                        profilePictureData = photoData,
                        clearProfilePicture = clearPhoto,
                        languageMode = lang,
                        voiceOption = voice
                    )
                },
                onPreviewVoice = { voice, lang, name ->
                    viewModel.previewVoice(
                        voiceOption = voice,
                        overrideLanguage = lang,
                        overrideDisplayName = name
                    )
                },
                onStopVoice = viewModel::stopSpeaking,
                onClearError = viewModel::clearProfileSaveError,
                onSignOut = { viewModel.signOut(credentialManager) }
            )
            return@KhizrTheme
        }

        val isFullScreenOverlay = uiState.currentDestination == KhizrDestination.LISTENING ||
            uiState.currentDestination == KhizrDestination.PROFILE_SETUP

        uiState.automationState.pendingConfirmationStep?.let { pendingStep ->
            AlertDialog(
                onDismissRequest = { viewModel.resolveAutomationConfirmation(false) },
                containerColor = themeSpec.surfacePrimary,
                titleContentColor = themeSpec.secondaryAccent,
                textContentColor = themeSpec.textSecondary,
                title = { Text("Confirm Assistant Action") },
                text = {
                    Text(
                        "KHIZR paused before performing:\n\"${pendingStep.description}\"\n\nDo you approve continuing?"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.resolveAutomationConfirmation(true) },
                        shape = themeSpec.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeSpec.successColor,
                            contentColor = themeSpec.onPrimaryAccent
                        )
                    ) {
                        Text("Approve Step")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.resolveAutomationConfirmation(false) }) {
                        Text("Stop Task", color = themeSpec.errorColor)
                    }
                }
            )
        }

        uiState.pendingScreenConsentQuestion?.let { question ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissScreenShareConsentPrompt() },
                containerColor = themeSpec.surfacePrimary,
                titleContentColor = themeSpec.primaryAccent,
                textContentColor = themeSpec.textSecondary,
                title = { Text("Enable Live Screen Understanding?") },
                text = {
                    Text(
                        "KHIZR will ask Android for Screen Sharing permission to inspect a single on-demand screenshot for:\n\"$question\"\n\nA persistent Android notification with a Stop button stays visible while active."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            mediaProjectionLauncher.launch(KhizrScreenCaptureManager.createConsentIntent(context))
                        },
                        shape = themeSpec.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeSpec.primaryAccent,
                            contentColor = themeSpec.onPrimaryAccent
                        )
                    ) {
                        Text("Continue")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissScreenShareConsentPrompt() }) {
                        Text("Cancel", color = themeSpec.errorColor)
                    }
                }
            )
        }

        uiState.pendingContactsPermissionPrompt?.let { query ->
            AlertDialog(
                onDismissRequest = { viewModel.dismissContactsPermissionPrompt() },
                containerColor = themeSpec.surfacePrimary,
                titleContentColor = themeSpec.secondaryAccent,
                textContentColor = themeSpec.textSecondary,
                title = { Text("Allow Contacts Access?") },
                text = {
                    Text(
                        "KHIZR needs Android Contacts permission (READ_CONTACTS) to find \"$query\" before opening WhatsApp or dialing.\n\nNo contact list is uploaded to servers."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS) },
                        shape = themeSpec.buttonShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = themeSpec.secondaryAccent,
                            contentColor = themeSpec.onSecondaryAccent
                        )
                    ) {
                        Text("Allow Contacts")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.dismissContactsPermissionPrompt() }) {
                        Text("Not Now", color = themeSpec.errorColor)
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
                    onToggleWakeWord = handleWakeToggle,
                    onSignOut = {
                        coroutineScope.launch { drawerState.close() }
                        viewModel.signOut(credentialManager)
                    }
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
                                    containerColor = themeSpec.errorContainerColor,
                                    contentColor = themeSpec.textPrimary,
                                    actionColor = themeSpec.primaryAccent
                                )
                            }
                        },
                        bottomBar = {
                            if (!isFullScreenOverlay && !useNavigationRail) {
                                NavigationBar(
                                    containerColor = themeSpec.navChromeColor,
                                    contentColor = themeSpec.primaryAccent,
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
                                                selectedIconColor = themeSpec.onPrimaryAccent,
                                                selectedTextColor = themeSpec.secondaryAccent,
                                                indicatorColor = themeSpec.primaryAccent,
                                                unselectedIconColor = themeSpec.textMuted,
                                                unselectedTextColor = themeSpec.textMuted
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
                                    containerColor = themeSpec.navChromeColor,
                                    contentColor = themeSpec.primaryAccent,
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
                                                selectedIconColor = themeSpec.onPrimaryAccent,
                                                selectedTextColor = themeSpec.secondaryAccent,
                                                indicatorColor = themeSpec.primaryAccent,
                                                unselectedIconColor = themeSpec.textMuted,
                                                unselectedTextColor = themeSpec.textMuted
                                            ),
                                            modifier = Modifier.testTag("nav_rail_${item.destination.route}")
                                        )
                                    }
                                }
                            }

                            Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                if (uiState.isPreviewingTheme && uiState.currentDestination != KhizrDestination.THEME_CUSTOMIZER) {
                                    val draft = uiState.effectiveThemeCustomization
                                    val canApply = uiState.entitlementState.isThemeUnlocked(draft.themeId)
                                    Surface(
                                        color = themeSpec.surfaceElevated.copy(alpha = 0.96f),
                                        border = BorderStroke(1.dp, themeSpec.secondaryAccent),
                                        shape = themeSpec.tileShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                            .testTag("global_theme_preview_banner")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Palette,
                                                contentDescription = null,
                                                tint = themeSpec.secondaryAccent,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Previewing ${themeSpec.displayName}",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                color = themeSpec.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = { viewModel.navigateTo(KhizrDestination.THEME_CUSTOMIZER) }
                                            ) {
                                                Text("Studio", color = themeSpec.primaryAccent)
                                            }
                                            TextButton(
                                                onClick = { viewModel.cancelThemePreview() },
                                                modifier = Modifier.testTag("global_preview_cancel_button")
                                            ) {
                                                Text("Cancel", color = themeSpec.errorColor)
                                            }
                                            Button(
                                                onClick = { viewModel.applyThemeCustomization(draft) },
                                                enabled = canApply,
                                                shape = themeSpec.buttonShape,
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = themeSpec.primaryAccent,
                                                    contentColor = themeSpec.onPrimaryAccent
                                                ),
                                                modifier = Modifier.testTag("global_preview_apply_button")
                                            ) {
                                                Text(if (canApply) "Apply" else "Locked")
                                            }
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                    Crossfade(
                                        targetState = uiState.currentDestination,
                                        label = "khizr_destination_crossfade"
                                    ) { destination ->
                                        when (destination) {
                                            KhizrDestination.SPLASH -> Unit

                                            KhizrDestination.THEME_CUSTOMIZER -> ThemeCustomizerScreen(
                                                uiState = uiState,
                                                onPreviewCustomization = viewModel::previewThemeCustomization,
                                                onCancelPreview = viewModel::cancelThemePreview,
                                                onApplyCustomization = { customization ->
                                                    viewModel.applyThemeCustomization(customization)
                                                },
                                                onResetToDefaults = viewModel::resetThemeCustomization,
                                                onRefreshEntitlement = viewModel::refreshEntitlement,
                                                onBack = { viewModel.navigateBack() }
                                            )

                                            KhizrDestination.PROFILE_SETUP,
                                            KhizrDestination.PROFILE_EDIT -> ProfileSetupEditScreen(
                                                isFirstTimeSetup = false,
                                                accountEmail = currentUser.email,
                                                suggestedFullName = currentUser.displayName,
                                                suggestedPhotoUrl = currentUser.photoUrl?.toString(),
                                                uiState = uiState,
                                                onSaveProfile = { fullName, displayName, photoData, clearPhoto, lang, voice ->
                                                    viewModel.saveUserProfile(
                                                        fullName = fullName,
                                                        preferredDisplayName = displayName,
                                                        profilePictureData = photoData,
                                                        clearProfilePicture = clearPhoto,
                                                        languageMode = lang,
                                                        voiceOption = voice
                                                    )
                                                },
                                                onPreviewVoice = { voice, lang, name ->
                                                    viewModel.previewVoice(
                                                        voiceOption = voice,
                                                        overrideLanguage = lang,
                                                        overrideDisplayName = name
                                                    )
                                                },
                                                onStopVoice = viewModel::stopSpeaking,
                                                onClearError = viewModel::clearProfileSaveError,
                                                onSignOut = { viewModel.signOut(credentialManager) },
                                                onBack = { viewModel.navigateBack() }
                                            )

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
                                                onPauseAutomation = viewModel::pauseAutomation,
                                                onResumeAutomation = viewModel::resumeAutomation,
                                                onConfirmAutomationStep = viewModel::resolveAutomationConfirmation,
                                                onSelectContactDisambiguation = viewModel::selectContactDisambiguation,
                                                onDismissContactDisambiguation = viewModel::dismissContactDisambiguation,
                                                onRequestScreenUnderstanding = { viewModel.requestScreenUnderstanding() },
                                                onStopScreenSharing = { viewModel.stopScreenCapture(context) }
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
                                                onPauseAutomation = viewModel::pauseAutomation,
                                                onResumeAutomation = viewModel::resumeAutomation,
                                                onConfirmAutomationStep = viewModel::resolveAutomationConfirmation,
                                                onDismissActionClarification = viewModel::dismissPendingActionClarification,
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
                                                onBack = { viewModel.navigateBack() },
                                                onStartContinuousVoice = {
                                                    if (checkMicPermission()) {
                                                        viewModel.startContinuousVoiceMode()
                                                    } else {
                                                        requestMicAndOptionallyListen(true, false)
                                                    }
                                                },
                                                onPauseContinuousVoice = viewModel::pauseContinuousVoiceMode,
                                                onResumeContinuousVoice = viewModel::resumeContinuousVoiceMode,
                                                onStopContinuousVoice = viewModel::stopContinuousVoiceMode,
                                                onRequestScreenUnderstanding = { viewModel.requestScreenUnderstanding() },
                                                onStopScreenSharing = { viewModel.stopScreenCapture(context) },
                                                onSelectContactDisambiguation = viewModel::selectContactDisambiguation,
                                                onDismissContactDisambiguation = viewModel::dismissContactDisambiguation,
                                                onStopAutomation = viewModel::stopAutomationImmediately,
                                                onPauseAutomation = viewModel::pauseAutomation,
                                                onResumeAutomation = viewModel::resumeAutomation,
                                                onConfirmAutomationStep = viewModel::resolveAutomationConfirmation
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
                                        onSelectCreativeStyle = viewModel::selectCreativeStyle,
                                        onSelectCreativeAspect = viewModel::selectCreativeAspect,
                                        onSelectCreativeDuration = viewModel::selectCreativeDuration,
                                        onSelectCreativeTextFormat = viewModel::selectCreativeTextFormat,
                                        onGenerateStyledImage = viewModel::generateStyledAiImage,
                                        onGenerateCreativeText = viewModel::generateCreativeText,
                                        onGenerateVideoWorkflow = viewModel::generateVideoWorkflow,
                                        onSpeakCreativeContent = viewModel::speakCreativeContent,
                                        onRunCreativePipeline = viewModel::runCreativePipeline,
                                        onCancelCreativePipeline = viewModel::cancelCreativePipeline,
                                        onClearCreativeStudio = viewModel::clearCreativeStudio,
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
                                        onBackToVoice = { viewModel.navigateBack() },
                                        onPreviewVoice = { voice -> viewModel.previewVoice(voice) },
                                        onSaveVoicePreference = { voice -> viewModel.saveVoiceSelection(voice) },
                                        onOpenEditProfile = { viewModel.navigateTo(KhizrDestination.PROFILE_EDIT) },
                                        onOpenThemeCustomizer = { viewModel.navigateTo(KhizrDestination.THEME_CUSTOMIZER) },
                                        onToggleContinuousVoice = viewModel::setContinuousVoiceMode,
                                        onToggleAlwaysActiveGreeting = viewModel::setAlwaysActiveGreetingEnabled,
                                        onToggleQuietHours = viewModel::setQuietHoursEnabled,
                                        onAdjustQuietStartHour = viewModel::adjustQuietStartHour,
                                        onAdjustQuietEndHour = viewModel::adjustQuietEndHour,
                                        onToggleOptInReminders = viewModel::setOptInRemindersEnabled,
                                        onAdjustReminderHour = viewModel::adjustReminderHour,
                                        onAdjustReminderMinute = viewModel::adjustReminderMinute,
                                        onSaveReminderLabel = viewModel::setReminderLabel,
                                        onDismissTodayReminder = viewModel::dismissTodayReminder,
                                        onOpenPermissions = { viewModel.navigateTo(KhizrDestination.PRIVACY_SECURITY) }
                                    )

                                    KhizrDestination.WAKE_WORD -> WakeWordScreen(
                                        uiState = uiState,
                                        onToggleAlwaysActive = handleWakeToggle,
                                        onToggleGreeting = viewModel::setAlwaysActiveGreetingEnabled,
                                        onToggleQuietHours = viewModel::setQuietHoursEnabled,
                                        onAdjustQuietStartHour = viewModel::adjustQuietStartHour,
                                        onAdjustQuietEndHour = viewModel::adjustQuietEndHour,
                                        onPauseAlwaysActive = viewModel::pauseAlwaysActive,
                                        onResumeAlwaysActive = viewModel::resumeAlwaysActive,
                                        onStopAlwaysActive = viewModel::stopAlwaysActive,
                                        onRequestMicPermission = { requestMicAndOptionallyListen(false, false) },
                                        onTestManualListening = { requestMicAndOptionallyListen(true, true) },
                                        onOpenBatterySettings = { viewModel.openBatteryOptimizationSettings(context) },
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
                                        onPauseAutomation = viewModel::pauseAutomation,
                                        onResumeAutomation = viewModel::resumeAutomation,
                                        onConfirmAutomationStep = viewModel::resolveAutomationConfirmation,
                                        onDismissActionClarification = viewModel::dismissPendingActionClarification,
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
                                        onBack = { viewModel.navigateBack() },
                                        onOpenEditProfile = { viewModel.navigateTo(KhizrDestination.PROFILE_EDIT) },
                                        onRequestContactsPermission = {
                                            contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                                        },
                                        onOpenNotificationSettings = {
                                            KhizrNotificationReaderService.openNotificationListenerSettings(context)
                                        },
                                        onClearNotificationMemory = {
                                            KhizrNotificationStore.clearAll()
                                            coroutineScope.launch {
                                                snackbarHostState.showSnackbar("Cleared notification memory buffer.")
                                            }
                                        },
                                        onStartScreenSharing = { viewModel.requestScreenUnderstanding() },
                                        onStopScreenSharing = { viewModel.stopScreenCapture(context) },
                                        onRequestLocationPermission = {
                                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                        },
                                        isAccessibilityEnabled = liveState.isAccessibilityEnabled,
                                        isOverlayPermissionGranted = liveState.isFloatingOverlayPermissionGranted,
                                        onOpenAccessibilitySettings = {
                                            KhizrAccessibilityStore.openAccessibilitySettings(context)
                                        },
                                        onOpenOverlaySettings = {
                                            KhizrFloatingOverlayController.openOverlayPermissionSettings(context)
                                        }
                                    )

                                    KhizrDestination.WEATHER -> WeatherDashboardScreen(
                                        uiState = uiState,
                                        onSearchCity = viewModel::loadWeatherForCity,
                                        onLoadMyArea = {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                viewModel.loadWeatherForMyArea()
                                            } else {
                                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                            }
                                        },
                                        onCompareCities = viewModel::compareWeatherCities,
                                        onSpeakBrief = viewModel::speakActiveWeatherBrief,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.SUBSCRIPTION -> SubscriptionScreen(
                                        uiState = uiState,
                                        onRefreshEntitlement = viewModel::refreshEntitlement,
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
                                        onToggleEditCode = viewModel::toggleBuilderCodeEditMode,
                                        onManualCodeChange = viewModel::updateBuilderCodeManually,
                                        onRevisionInstructionChange = viewModel::updateBuilderRevisionInstruction,
                                        onApplyRevision = viewModel::applyBuilderRevision,
                                        onDebugFix = viewModel::debugAndFixBuilderProject,
                                        onUndoRevision = viewModel::undoBuilderRevision,
                                        onRevalidate = viewModel::revalidateBuilderProject,
                                        onRuntimeError = viewModel::recordBuilderRuntimeError,
                                        onSelectProjectFile = viewModel::selectBuilderProjectFile,
                                        onAddProjectFile = viewModel::addBuilderProjectFile,
                                        onDeleteProjectFile = viewModel::deleteBuilderProjectFile,
                                        onAddBackendScaffold = viewModel::addWebsiteBackendScaffold,
                                        onBack = { viewModel.navigateBack() }
                                    )

                                    KhizrDestination.LIVE_INTERACTION -> LiveInteractionScreen(
                                        liveState = liveState,
                                        presenceSnapshot = presenceSnapshot,
                                        previewBitmap = livePreviewBitmap,
                                        onStartLiveSession = {
                                            val isMetered = uiState.networkLabel.contains("cellular", ignoreCase = true) ||
                                                uiState.networkLabel.contains("mobile", ignoreCase = true)
                                            liveCoordinator.startLiveSession(
                                                isOnline = uiState.isOnline,
                                                isMetered = isMetered
                                            )
                                            if (!uiState.screenCaptureState.isSessionActive) {
                                                mediaProjectionLauncher.launch(
                                                    KhizrScreenCaptureManager.createConsentIntent(context)
                                                )
                                            }
                                            if (!checkMicPermission()) {
                                                pendingListenAfterGrant = false
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        },
                                        onStopAllNow = {
                                            KhizrPresenceStateManager.dispatchStopSession()
                                        },
                                        onPauseSession = liveCoordinator::pauseSession,
                                        onResumeSession = liveCoordinator::resumeSession,
                                        onTakeManualControl = { KhizrPresenceStateManager.dispatchManualControl() },
                                        onToggleMute = liveCoordinator::toggleMute,
                                        onRetryLast = liveCoordinator::retryLastInstruction,
                                        onToggleOverlayVisible = liveCoordinator::setOverlayVisible,
                                        onSelectInputMode = liveCoordinator::setInputMode,
                                        onSelectQuality = liveCoordinator::setFrameQuality,
                                        onSubmitInstruction = { cmd ->
                                            liveCoordinator.submitLiveInstruction(
                                                instruction = cmd,
                                                languageMode = latestPreferences.languageMode,
                                                responseStyle = latestPreferences.responseStyle,
                                                userDisplayName = latestPreferences.userName,
                                                isOnline = latestIsOnline,
                                                autoSpeak = latestPreferences.autoSpeak
                                            )
                                        },
                                        onTriggerMicCapture = {
                                            liveVoiceArmed = true
                                            lastForwardedLiveUtterance = uiState.lastUserUtterance.trim()
                                            requestMicAndOptionallyListen(true, false)
                                        },
                                        onResolveConfirmation = liveCoordinator::resolvePendingConfirmation,
                                        onOpenAccessibilitySettings = {
                                            KhizrAccessibilityStore.openAccessibilitySettings(context)
                                        },
                                        onOpenOverlaySettings = {
                                            KhizrFloatingOverlayController.openOverlayPermissionSettings(context)
                                        },
                                        onBack = { viewModel.navigateBack() }
                                    )
                                }
                            }
                        }
                    }

                    // Always-available in-app KHIZR crowned K presence fallback & control panel
                    if (!presenceSnapshot.hasOverlayPermission || uiState.currentDestination != KhizrDestination.LIVE_INTERACTION) {
                        KhizrInAppPresenceOverlay(
                            snapshot = presenceSnapshot,
                            onTogglePanel = { KhizrPresenceStateManager.togglePanelExpanded() },
                            onToggleExpandSize = { KhizrPresenceStateManager.togglePanelExpandedSize() },
                            onMinimizeToOrb = { KhizrPresenceStateManager.minimizeToOrb() },
                            onVoiceTalk = { requestMicAndOptionallyListen(true, false) },
                            onInterruptVoice = {
                                if (checkMicPermission()) {
                                    viewModel.interruptAndStartVoiceListening()
                                } else {
                                    requestMicAndOptionallyListen(true, false)
                                }
                            },
                            onPauseOrResume = { KhizrPresenceStateManager.dispatchPauseOrResume() },
                            onToggleMute = { KhizrPresenceStateManager.dispatchToggleMute() },
                            onManualControl = { KhizrPresenceStateManager.dispatchManualControl() },
                            onStopSession = { KhizrPresenceStateManager.dispatchStopSession() },
                            onRetry = { KhizrPresenceStateManager.dispatchRetry() },
                            onOpenLiveScreen = {
                                KhizrPresenceStateManager.minimizeToOrb()
                                viewModel.navigateTo(KhizrDestination.LIVE_INTERACTION)
                            },
                            onRequestOverlayPermission = {
                                KhizrFloatingOverlayController.openOverlayPermissionSettings(context)
                            }
                        )
                    }
                }
            }
        }
    }
}
}
}
