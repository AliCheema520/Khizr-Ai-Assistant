package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrGlassCard
import com.example.ui.components.KhizrHorizontalWaveform
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.theme.BrushedSilver
import com.example.ui.theme.CyanBorderSubtle
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.FrostWhite
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SilverChrome

@Composable
fun ListeningScreen(
    uiState: KhizrUiState,
    onFinishListening: () -> Unit,
    onCancelListening: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCancelListening)

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = stringResource(R.string.listening_title),
                    style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                    color = FrostWhite
                )
                Text(
                    text = if (uiState.isTranscribing) {
                        "Transcribing via Gemini…"
                    } else {
                        stringResource(R.string.listening_subtitle)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = BrushedSilver
                )
            }

            KhizrVoiceCore(
                status = uiState.status,
                rmsLevel = uiState.rmsLevel,
                onMicClick = onFinishListening,
                minSize = 230.dp,
                maxSize = 288.dp,
                buttonSize = 98.dp
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                KhizrHorizontalWaveform(
                    active = uiState.isListening || uiState.isTranscribing,
                    rmsLevel = uiState.rmsLevel,
                    barHeight = 40.dp
                )

                Text(
                    text = stringResource(R.string.listening_hey_khizr),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = SilverChrome
                )
                Text(
                    text = uiState.recognitionStatusText.ifBlank {
                        stringResource(R.string.listening_im_listening)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrushedSilver,
                    textAlign = TextAlign.Center
                )

                val transcriptPreview = uiState.partialTranscript.ifBlank { uiState.lastUserUtterance }
                if (transcriptPreview.isNotBlank()) {
                    KhizrGlassCard(
                        highlighted = true,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        UrduAwareText(
                            text = transcriptPreview,
                            style = MaterialTheme.typography.bodyLarge,
                            color = FrostWhite,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onCancelListening,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CyanBorderSubtle),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("listening_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = null,
                            tint = SilverChrome,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.action_cancel),
                            style = MaterialTheme.typography.labelLarge,
                            color = SilverChrome
                        )
                    }

                    if (uiState.isListening) {
                        Button(
                            onClick = onFinishListening,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianVoid
                            ),
                            modifier = Modifier
                                .height(50.dp)
                                .testTag("listening_send_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Send",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }
    }
}
