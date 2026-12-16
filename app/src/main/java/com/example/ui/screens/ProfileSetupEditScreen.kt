package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.auth.AvatarImageProcessor
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.VoiceGender
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrAtmosphereBackground
import com.example.ui.components.KhizrAvatarImage
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrTopBar
import com.example.ui.theme.AlertCoral
import com.example.ui.theme.AlertCoralContainer
import com.example.ui.theme.BrightGold
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.GoldBorderBright
import com.example.ui.theme.IceCyan
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.SilverChrome
import com.example.ui.theme.TacticalNavy
import com.example.ui.theme.TelemetrySlate
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSetupEditScreen(
    isFirstTimeSetup: Boolean,
    accountEmail: String?,
    suggestedFullName: String?,
    suggestedPhotoUrl: String?,
    uiState: KhizrUiState,
    onSaveProfile: (
        fullName: String,
        preferredDisplayName: String,
        profilePictureData: String?,
        clearProfilePicture: Boolean,
        languageMode: LanguageMode,
        voiceOption: KhizrVoiceOption
    ) -> Unit,
    onPreviewVoice: (KhizrVoiceOption, LanguageMode, String) -> Unit,
    onStopVoice: () -> Unit,
    onClearError: () -> Unit = {},
    onSignOut: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (!isFirstTimeSetup && onBack != null) {
        BackHandler(onBack = onBack)
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val existingProfile = uiState.activeProfile
    val initialFullName = remember(existingProfile?.fullName, uiState.preferences.fullName, suggestedFullName) {
        existingProfile?.fullName?.takeIf { it.isNotBlank() }
            ?: uiState.preferences.fullName.takeIf { it.isNotBlank() }
            ?: suggestedFullName.orEmpty()
    }
    val initialDisplayName = remember(existingProfile?.preferredDisplayName, uiState.preferences.userName, initialFullName) {
        val current = existingProfile?.preferredDisplayName?.takeIf { it.isNotBlank() }
            ?: uiState.preferences.userName.takeIf { it.isNotBlank() && it != "Friend" }
        current ?: initialFullName.trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    }
    val initialPhoto = remember(existingProfile?.profilePictureData, uiState.preferences.profilePictureData, suggestedPhotoUrl) {
        existingProfile?.profilePictureData?.takeIf { it.isNotBlank() }
            ?: uiState.preferences.profilePictureData?.takeIf { it.isNotBlank() }
            ?: if (isFirstTimeSetup) suggestedPhotoUrl?.takeIf { it.isNotBlank() } else null
    }
    val initialLanguage = remember(existingProfile?.preferredLanguage, uiState.preferences.languageMode) {
        existingProfile?.resolvedLanguageMode() ?: uiState.preferences.languageMode
    }
    val initialVoice = remember(existingProfile?.preferredVoiceId, uiState.preferences.preferredVoiceId) {
        existingProfile?.resolvedVoiceOption() ?: uiState.selectedVoiceOption
    }

    var fullName by remember(initialFullName) { mutableStateOf(initialFullName) }
    var displayName by remember(initialDisplayName) { mutableStateOf(initialDisplayName) }
    var photoData by remember(initialPhoto) { mutableStateOf(initialPhoto) }
    var clearPhotoRequested by remember(initialPhoto) { mutableStateOf(false) }
    var selectedLanguage by remember(initialLanguage) { mutableStateOf(initialLanguage) }
    var selectedGender by remember(initialVoice) { mutableStateOf(initialVoice.gender) }
    var selectedVoice by remember(initialVoice) { mutableStateOf(initialVoice) }
    var localError by remember { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isProcessingPhoto = true
            localError = null
            onClearError()
            scope.launch {
                val res = AvatarImageProcessor.encodeAvatarDataUri(context, uri)
                isProcessingPhoto = false
                res.onSuccess { dataUri ->
                    photoData = dataUri
                    clearPhotoRequested = false
                }.onFailure { err ->
                    localError = err.localizedMessage ?: "Unable to load selected photo."
                }
            }
        }
    }

    val effectiveError = localError ?: uiState.profileSaveError

    val content: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isFirstTimeSetup) Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                    else Modifier
                ),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (isFirstTimeSetup) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.profile_setup_title),
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = FrostWhite
                        )
                        Text(
                            text = stringResource(R.string.profile_setup_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = BrushedSilver
                        )
                        if (!accountEmail.isNullOrBlank()) {
                            Text(
                                text = "Signed in as $accountEmail",
                                style = MaterialTheme.typography.labelSmall,
                                color = IceCyan
                            )
                        }
                    }
                } else {
                    KhizrTopBar(
                        title = stringResource(R.string.profile_edit_title),
                        subtitle = accountEmail ?: "Manage your personal KHIZR profile & assistant voice",
                        onBack = { onBack?.invoke() }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (!effectiveError.isNullOrBlank()) {
                        Surface(
                            color = AlertCoralContainer.copy(alpha = 0.9f),
                            border = BorderStroke(1.dp, AlertCoral),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = effectiveError,
                                style = MaterialTheme.typography.bodySmall,
                                color = FrostWhite,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }

                    // Profile Picture Card
                    KhizrGlassCard(
                        highlighted = true,
                        accentGold = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                KhizrAvatarImage(
                                    profilePictureData = photoData,
                                    displayName = displayName.ifBlank { fullName.ifBlank { "KHIZR User" } },
                                    size = 72.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Profile Photo (Optional)",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = FrostWhite
                                    )
                                    Text(
                                        text = "Synced across KHIZR Android and CheemaAiTech",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrushedSilver
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = !isProcessingPhoto && !uiState.isSavingProfile,
                                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.7f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_upload_photo_button")
                                ) {
                                    if (isProcessingPhoto) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = IceCyan,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Processing…", color = IceCyan)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoLibrary,
                                            contentDescription = null,
                                            tint = IceCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (photoData.isNullOrBlank()) "Upload Photo" else "Replace Photo",
                                            color = IceCyan
                                        )
                                    }
                                }

                                if (!photoData.isNullOrBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            photoData = null
                                            clearPhotoRequested = true
                                        },
                                        enabled = !isProcessingPhoto && !uiState.isSavingProfile,
                                        border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.65f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_remove_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove profile picture",
                                            tint = AlertCoral,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Remove", color = AlertCoral)
                                    }
                                }
                            }
                        }
                    }

                    // Identity Fields Card
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Personal Identity",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SilverChrome
                            )
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = {
                                    fullName = it
                                    localError = null
                                    onClearError()
                                },
                                label = { Text("Full Name") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = BrightGold,
                                    unfocusedBorderColor = CyanBorderSubtle,
                                    focusedTextColor = FrostWhite,
                                    unfocusedTextColor = FrostWhite,
                                    focusedLabelColor = BrightGold,
                                    unfocusedLabelColor = BrushedSilver
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_full_name_input")
                            )
                            OutlinedTextField(
                                value = displayName,
                                onValueChange = {
                                    displayName = it
                                    localError = null
                                    onClearError()
                                },
                                label = { Text("Preferred Display Name (How KHIZR addresses you)") },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = ElectricCyan,
                                    unfocusedBorderColor = CyanBorderSubtle,
                                    focusedTextColor = FrostWhite,
                                    unfocusedTextColor = FrostWhite,
                                    focusedLabelColor = ElectricCyan,
                                    unfocusedLabelColor = BrushedSilver
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("profile_display_name_input")
                            )
                        }
                    }

                    // Preferred Language Card
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Preferred Language",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = SilverChrome
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LanguageMode.entries.forEach { mode ->
                                    val selected = mode == selectedLanguage
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) ElectricCyan.copy(alpha = 0.2f) else DeepNavy.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) ElectricCyan else CyanBorderSubtle
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedLanguage = mode }
                                            .testTag("profile_lang_${mode.code.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                        ) {
                                            Text(
                                                text = mode.displayName,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (selected) IceCyan else FrostWhite
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Dual Voice Preference Card
                    KhizrGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RecordVoiceOver,
                                    contentDescription = null,
                                    tint = BrightGold,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Preferred Assistant Voice",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = SilverChrome
                                )
                            }
                            Text(
                                text = "Choose a genuine Male or Female voice. KHIZR never uses pitch-shifting to fake voices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TelemetrySlate
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VoiceGender.entries.forEach { gender ->
                                    val isTabSelected = gender == selectedGender
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isTabSelected) BrightGold.copy(alpha = 0.22f) else DeepNavy.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isTabSelected) GoldBorderBright else CyanBorderSubtle
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                selectedGender = gender
                                                if (selectedVoice.gender != gender) {
                                                    selectedVoice = KhizrVoiceCatalog.voicesFor(gender).first()
                                                }
                                            }
                                            .testTag("profile_voice_gender_${gender.code.lowercase()}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                                        ) {
                                            Text(
                                                text = "${gender.displayName} Voices",
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                color = if (isTabSelected) BrightGold else SilverChrome
                                            )
                                        }
                                    }
                                }
                            }

                            val voicesForTab = KhizrVoiceCatalog.voicesFor(selectedGender)
                            voicesForTab.forEach { voice ->
                                val isChosen = voice.id == selectedVoice.id
                                val isThisPreviewing =
                                    (uiState.isSpeaking || uiState.isPreparingSpeech) &&
                                        uiState.voicePreviewId == voice.id

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isChosen) PulseEmerald.copy(alpha = 0.14f)
                                            else TacticalNavy.copy(alpha = 0.65f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isChosen) PulseEmerald else CyanBorderSubtle,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedVoice = voice }
                                        .testTag("profile_voice_option_${voice.id.lowercase()}")
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = voice.labelWithGender,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = if (isChosen) FrostWhite else SilverChrome
                                        )
                                        Text(
                                            text = voice.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = BrushedSilver
                                        )
                                        Text(
                                            text = voice.supportedLanguagesSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = IceCyan
                                        )
                                    }
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected voice",
                                            tint = PulseEmerald
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (isThisPreviewing) {
                                                onStopVoice()
                                            } else {
                                                onPreviewVoice(
                                                    voice,
                                                    selectedLanguage,
                                                    displayName.ifBlank { fullName.ifBlank { "Friend" } }
                                                )
                                            }
                                        },
                                        modifier = Modifier.testTag("profile_preview_voice_${voice.id.lowercase()}")
                                    ) {
                                        Icon(
                                            imageVector = if (isThisPreviewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                            contentDescription = if (isThisPreviewing) "Stop preview" else "Preview ${voice.displayName}",
                                            tint = ElectricCyan
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            val cleanFull = fullName.trim()
                            val cleanDisplay = displayName.trim().ifBlank {
                                cleanFull.split(Regex("\\s+")).firstOrNull().orEmpty()
                            }
                            if (cleanFull.isEmpty()) {
                                localError = "Please enter your full name."
                            } else if (cleanDisplay.isEmpty()) {
                                localError = "Please enter a preferred display name."
                            } else {
                                localError = null
                                onSaveProfile(
                                    cleanFull,
                                    cleanDisplay,
                                    photoData,
                                    clearPhotoRequested,
                                    selectedLanguage,
                                    selectedVoice
                                )
                            }
                        },
                        enabled = !uiState.isSavingProfile && !isProcessingPhoto,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrightGold,
                            contentColor = ObsidianVoid
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("save_profile_button")
                    ) {
                        if (uiState.isSavingProfile) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = ObsidianVoid,
                                strokeWidth = 2.dp
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Saving Profile…",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        } else {
                            Text(
                                text = if (isFirstTimeSetup) "Complete Setup & Enter KHIZR" else "Save Profile Changes",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    if (onSignOut != null) {
                        OutlinedButton(
                            onClick = onSignOut,
                            enabled = !uiState.isSavingProfile,
                            border = BorderStroke(1.dp, AlertCoral.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = AlertCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_sign_out),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = AlertCoral
                            )
                        }
                    }
                }
            }
        }
    }

    if (isFirstTimeSetup) {
        KhizrAtmosphereBackground(modifier = modifier.fillMaxSize()) {
            content()
        }
    } else {
        Box(modifier = modifier.fillMaxSize()) {
            content()
        }
    }
}
