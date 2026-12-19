package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.ui.theme.LocalKhizrTheme

/**
 * Renders a user's personal profile avatar from either:
 * - An `https://` Google/CDN image URL via Coil [AsyncImage]
 * - A synced `data:image/...;base64,...` data URI decoded to an [androidx.compose.ui.graphics.ImageBitmap]
 * - Or a crisp monogram fallback derived from [displayName] (never hardcoded to another user).
 */
@Composable
fun KhizrAvatarImage(
    profilePictureData: String?,
    displayName: String,
    size: Dp = 54.dp,
    borderColor: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val theme = LocalKhizrTheme.current
    val resolvedBorder = if (borderColor == Color.Unspecified) theme.borderBright else borderColor
    val cleanUrl = profilePictureData?.trim().orEmpty()
    val decodedBitmap = remember(cleanUrl) {
        if (cleanUrl.startsWith("data:image/", ignoreCase = true) && cleanUrl.contains("base64,")) {
            runCatching {
                val base64Part = cleanUrl.substringAfter("base64,")
                val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    val initials = remember(displayName) {
        val parts = displayName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "KH"
        }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(theme.surfaceContainer, theme.voidBackground)
                )
            )
            .border(1.5.dp, resolvedBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            decodedBitmap != null -> {
                Image(
                    bitmap = decodedBitmap,
                    contentDescription = "$displayName avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            cleanUrl.startsWith("https://", ignoreCase = true) -> {
                AsyncImage(
                    model = cleanUrl,
                    contentDescription = "$displayName avatar",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    theme.secondaryAccent.copy(alpha = 0.28f),
                                    theme.primaryAccent.copy(alpha = 0.14f),
                                    theme.surfacePrimary
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.secondaryAccent
                    )
                }
            }
        }
    }
}
