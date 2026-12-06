package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val KhizrDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = GlassNavy,
    onPrimaryContainer = IceCyan,
    secondary = MetallicGold,
    onSecondary = ObsidianVoid,
    secondaryContainer = TacticalNavy,
    onSecondaryContainer = BrightGold,
    tertiary = PulseEmerald,
    onTertiary = ObsidianVoid,
    background = ObsidianVoid,
    onBackground = FrostWhite,
    surface = DeepNavy,
    onSurface = FrostWhite,
    surfaceVariant = TacticalNavy,
    onSurfaceVariant = BrushedSilver,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = TacticalNavy,
    surfaceContainerHigh = GlassNavy,
    surfaceContainerHighest = ElevatedNavy,
    outline = CyanBorderSubtle,
    outlineVariant = DimSlate,
    error = AlertCoral,
    onError = FrostWhite,
    errorContainer = AlertCoralContainer,
    onErrorContainer = FrostWhite
)

private val KhizrShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KhizrTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = KhizrDarkColorScheme,
        typography = KhizrTypography,
        shapes = KhizrShapes,
        content = content
    )
}
