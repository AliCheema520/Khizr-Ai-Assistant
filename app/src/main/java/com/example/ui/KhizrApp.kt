package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.model.KhizrTab
import com.example.ui.components.KhizrAtmosphereBackground
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceDashboardScreen
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralContainer
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GlassNavy
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelemetrySlate

private data class NavItemSpec(
    val tab: KhizrTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val khizrNavItems = listOf(
    NavItemSpec(
        tab = KhizrTab.VOICE,
        labelRes = R.string.nav_voice,
        selectedIcon = Icons.Filled.GraphicEq,
        unselectedIcon = Icons.Outlined.GraphicEq
    ),
    NavItemSpec(
        tab = KhizrTab.CHAT,
        labelRes = R.string.nav_chat,
        selectedIcon = Icons.AutoMirrored.Filled.Chat,
        unselectedIcon = Icons.AutoMirrored.Outlined.Chat
    ),
    NavItemSpec(
        tab = KhizrTab.HISTORY,
        labelRes = R.string.nav_history,
        selectedIcon = Icons.Filled.History,
        unselectedIcon = Icons.Outlined.History
    ),
    NavItemSpec(
        tab = KhizrTab.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Tune,
        unselectedIcon = Icons.Outlined.Tune
    )
)

@Composable
fun KhizrApp(
    viewModel: KhizrViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingListenAfterGrant by remember { mutableStateOf(false) }

    val checkMicPermission: () -> Boolean = {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    // Keep permission state synced on initial composition and when returning from System Settings
    LaunchedEffect(Unit) {
        viewModel.updateMicPermission(checkMicPermission())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.updateMicPermission(checkMicPermission())
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackgrounded()
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        viewModel.updateMicPermission(isGranted)
        if (isGranted && pendingListenAfterGrant) {
            pendingListenAfterGrant = false
            viewModel.startVoiceListening()
        } else {
            pendingListenAfterGrant = false
        }
    }

    val requestMicAndOptionallyListen: (Boolean) -> Unit = { startListeningIfGranted ->
        if (checkMicPermission()) {
            viewModel.updateMicPermission(true)
            if (startListeningIfGranted) {
                viewModel.onVoiceCorePressed()
            }
        } else {
            pendingListenAfterGrant = startListeningIfGranted
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val openAndroidAppSettings: () -> Unit = {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        context.startActivity(intent)
    }

    // Surface errors transparently in the HUD snackbar
    LaunchedEffect(uiState.errorMessage) {
        val err = uiState.errorMessage
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(
                message = err,
                withDismissAction = true
            )
            viewModel.clearError()
        }
    }

    KhizrAtmosphereBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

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
                    if (!useNavigationRail) {
                        NavigationBar(
                            containerColor = DeepNavy.copy(alpha = 0.96f),
                            contentColor = IceCyan,
                            windowInsets = WindowInsets.navigationBars,
                            tonalElevation = 0.dp
                        ) {
                            khizrNavItems.forEach { item ->
                                val selected = uiState.selectedTab == item.tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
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
                                        selectedTextColor = IceCyan,
                                        indicatorColor = ElectricCyan,
                                        unselectedIconColor = TelemetrySlate,
                                        unselectedTextColor = TelemetrySlate
                                    ),
                                    modifier = Modifier.testTag("nav_tab_${item.tab.route}")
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
                            khizrNavItems.forEach { item ->
                                val selected = uiState.selectedTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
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
                                        selectedTextColor = IceCyan,
                                        indicatorColor = ElectricCyan,
                                        unselectedIconColor = TelemetrySlate,
                                        unselectedTextColor = TelemetrySlate
                                    ),
                                    modifier = Modifier.testTag("nav_rail_${item.tab.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Crossfade(
                            targetState = uiState.selectedTab,
                            label = "khizr_tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                KhizrTab.VOICE -> VoiceDashboardScreen(
                                    uiState = uiState,
                                    onCentralMicClick = { requestMicAndOptionallyListen(true) },
                                    onRequestMicPermission = { requestMicAndOptionallyListen(false) },
                                    onSelectLanguage = viewModel::setLanguageMode,
                                    onQuickPromptClick = { prompt ->
                                        viewModel.sendMessage(prompt)
                                    },
                                    onOpenChat = { viewModel.selectTab(KhizrTab.CHAT) },
                                    onNewSession = viewModel::startNewSession,
                                    onSpeakText = viewModel::speakMessage,
                                    onStopSpeaking = viewModel::stopSpeaking
                                )

                                KhizrTab.CHAT -> ChatScreen(
                                    uiState = uiState,
                                    onSendMessage = { text -> viewModel.sendMessage(text) },
                                    onMicClick = { requestMicAndOptionallyListen(true) },
                                    onSelectLanguage = viewModel::setLanguageMode,
                                    onNewSession = viewModel::startNewSession,
                                    onSpeakMessage = viewModel::speakMessage,
                                    onStopSpeaking = viewModel::stopSpeaking,
                                    onBackToVoice = { viewModel.selectTab(KhizrTab.VOICE) }
                                )

                                KhizrTab.HISTORY -> HistoryScreen(
                                    uiState = uiState,
                                    onOpenSession = { id -> viewModel.openSession(id, navigateToChat = true) },
                                    onDeleteSession = viewModel::deleteSession,
                                    onClearAll = viewModel::clearAllHistory,
                                    onStartChat = { viewModel.selectTab(KhizrTab.CHAT) },
                                    onBackToVoice = { viewModel.selectTab(KhizrTab.VOICE) }
                                )

                                KhizrTab.SETTINGS -> SettingsScreen(
                                    uiState = uiState,
                                    onSelectLanguage = viewModel::setLanguageMode,
                                    onSelectVoiceEngine = viewModel::setVoiceInputEngine,
                                    onToggleAutoSpeak = viewModel::setAutoSpeak,
                                    onVoicePitchChange = viewModel::setVoicePitch,
                                    onVoiceRateChange = viewModel::setVoiceRate,
                                    onTestVoice = viewModel::testVoice,
                                    onStopVoice = viewModel::stopSpeaking,
                                    onRequestMicPermission = { requestMicAndOptionallyListen(false) },
                                    onOpenAppSettings = openAndroidAppSettings,
                                    onBackToVoice = { viewModel.selectTab(KhizrTab.VOICE) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
