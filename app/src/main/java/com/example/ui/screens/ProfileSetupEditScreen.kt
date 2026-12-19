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
import com.example.ui.theme.LocalKhizrTheme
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
    val theme = LocalKhizrTheme.current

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
                            color = theme.textPrimary
                        )
                        Text(
                            text = stringResource(R.string.profile_setup_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.textSecondary
                        )
                        if (!accountEmail.isNullOrBlank()) {
                            Text(
                                text = "Signed in as $accountEmail",
                                style = MaterialTheme.typography.labelSmall,
                                color = theme.primaryAccent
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
                            color = theme.errorContainerColor.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, theme.errorColor),
                            shape = theme.tileShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = effectiveError,
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textPrimary,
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
                                        color = theme.textPrimary
                                    )
                                    Text(
                                        text = "Synced across KHIZR Android and CheemaAiTech",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = theme.textSecondary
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
                                    border = BorderStroke(1.dp, theme.primaryAccent.copy(alpha = 0.7f)),
                                    shape = theme.buttonShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("profile_upload_photo_button")
                                ) {
                                    if (isProcessingPhoto) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = theme.primaryAccent,
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text("Processing…", color = theme.primaryAccent)
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.PhotoLibrary,
                                            contentDescription = null,
                                            tint = theme.primaryAccent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = if (photoData.isNullOrBlank()) "Upload Photo" else "Replace Photo",
                                            color = theme.primaryAccent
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
                                        border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.65f)),
                                        shape = theme.buttonShape,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("profile_remove_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove profile picture",
                                            tint = theme.errorColor,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Remove", color = theme.errorColor)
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
                                color = theme.textPrimary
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
                                    focusedBorderColor = theme.secondaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle,
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary,
                                    focusedLabelColor = theme.secondaryAccent,
                                    unfocusedLabelColor = theme.textSecondary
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
                                    focusedBorderColor = theme.primaryAccent,
                                    unfocusedBorderColor = theme.borderSubtle,
                                    focusedTextColor = theme.textPrimary,
                                    unfocusedTextColor = theme.textPrimary,
                                    focusedLabelColor = theme.primaryAccent,
                                    unfocusedLabelColor = theme.textSecondary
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
                                color = theme.textPrimary
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LanguageMode.entries.forEach { mode ->
                                    val selected = mode == selectedLanguage
                                    Surface(
                                        shape = theme.buttonShape,
                                        color = if (selected) theme.primaryAccent.copy(alpha = 0.2f) else theme.surfaceContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (selected) theme.primaryAccent else theme.borderSubtle
                                        ),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .clip(theme.buttonShape)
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
                                                color = if (selected) theme.primaryAccent else theme.textPrimary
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
                                    tint = theme.secondaryAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Preferred Assistant Voice",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = theme.textPrimary
                                )
                            }
                            Text(
                                text = "Choose a genuine Male or Female voice. KHIZR never uses pitch-shifting to fake voices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = theme.textMuted
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                VoiceGender.entries.forEach { gender ->
                                    val isTabSelected = gender == selectedGender
                                    Surface(
                                        shape = theme.tileShape,
                                        color = if (isTabSelected) theme.secondaryAccent.copy(alpha = 0.22f) else theme.surfaceContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            if (isTabSelected) theme.borderBright else theme.borderSubtle
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(theme.tileShape)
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
                                                color = if (isTabSelected) theme.secondaryAccent else theme.textPrimary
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
                                        .clip(theme.tileShape)
                                        .background(
                                            if (isChosen) theme.successColor.copy(alpha = 0.14f)
                                            else theme.surfaceContainer.copy(alpha = 0.65f)
                                        )
                                        .border(
                                            1.dp,
                                            if (isChosen) theme.successColor else theme.borderSubtle,
                                            theme.tileShape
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
                                            color = theme.textPrimary
                                        )
                                        Text(
                                            text = voice.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = theme.textSecondary
                                        )
                                        Text(
                                            text = voice.supportedLanguagesSummary,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = theme.primaryAccent
                                        )
                                    }
                                    if (isChosen) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Selected voice",
                                            tint = theme.successColor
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
                                            tint = theme.primaryAccent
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
                            containerColor = theme.secondaryAccent,
                            contentColor = theme.onSecondaryAccent
                        ),
                        shape = theme.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("save_profile_button")
                    ) {
                        if (uiState.isSavingProfile) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = theme.onSecondaryAccent,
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
                            border = BorderStroke(1.dp, theme.errorColor.copy(alpha = 0.7f)),
                            shape = theme.buttonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("sign_out_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = null,
                                tint = theme.errorColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.action_sign_out),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = theme.errorColor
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
