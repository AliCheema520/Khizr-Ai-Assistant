package com.example.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class ThemeTier(val code: String, val badgeLabel: String) {
    FREE("FREE", "FREE"),
    PREMIUM("PREMIUM", "PREMIUM")
}

enum class KhizrThemeId(
    val code: String,
    val displayName: String,
    val tagline: String,
    val tier: ThemeTier,
    val supportsLightMode: Boolean = false
) {
    CLASSIC_BLUE(
        code = "CLASSIC_BLUE",
        displayName = "Classic Blue",
        tagline = "Futuristic orbital HUD with cyan-gold telemetry",
        tier = ThemeTier.FREE,
        supportsLightMode = false
    ),
    MIDNIGHT_BLACK(
        code = "MIDNIGHT_BLACK",
        displayName = "Midnight Black",
        tagline = "Monochrome obsidian & flowing liquid silver waves",
        tier = ThemeTier.FREE,
        supportsLightMode = true
    ),
    NEON_PURPLE(
        code = "NEON_PURPLE",
        displayName = "Neon Purple",
        tagline = "Cyber-city matrix with floating geometric crystal core",
        tier = ThemeTier.FREE,
        supportsLightMode = false
    ),
    ROYAL_GOLD(
        code = "ROYAL_GOLD",
        displayName = "Royal Gold",
        tagline = "Imperial palace luxury, filigree crown orb & serif headings",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = true
    ),
    HOLOGRAPHIC(
        code = "HOLOGRAPHIC",
        displayName = "Holographic",
        tagline = "Iridescent floating glass panels & prismatic 3D core",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = false
    ),
    CRIMSON_CORE(
        code = "CRIMSON_CORE",
        displayName = "Crimson Core",
        tagline = "High-contrast tactical red reactor & angular geometry",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = false
    ),
    EMERALD_ELITE(
        code = "EMERALD_ELITE",
        displayName = "Emerald Elite",
        tagline = "Organic biometric digital forest & hexagonal prism core",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = true
    ),
    AURORA_DREAM(
        code = "AURORA_DREAM",
        displayName = "Aurora Dream",
        tagline = "Polar northern lights, mountain dusk & poetic flow",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = true
    ),
    COSMIC_NEXUS(
        code = "COSMIC_NEXUS",
        displayName = "Cosmic Nexus",
        tagline = "Deep-space galaxy starfield & orbital constellation core",
        tier = ThemeTier.PREMIUM,
        supportsLightMode = false
    );

    val isPremium: Boolean get() = tier == ThemeTier.PREMIUM

    companion object {
        val freeThemes: List<KhizrThemeId> get() = entries.filter { it.tier == ThemeTier.FREE }
        val premiumThemes: List<KhizrThemeId> get() = entries.filter { it.tier == ThemeTier.PREMIUM }

        fun fromCode(code: String?): KhizrThemeId {
            return entries.firstOrNull { it.code == code } ?: CLASSIC_BLUE
        }
    }
}

enum class CoreGeometryStyle {
    ORBITAL_HUD,
    MONOCHROME_WAVE,
    CYBER_CRYSTAL,
    ROYAL_CROWN_ORB,
    HOLOGRAPHIC_PRISM,
    CRIMSON_TURBINE,
    EMERALD_LOTUS,
    AURORA_RIBBON,
    COSMIC_CONSTELLATION
}

enum class BackgroundArtworkStyle(val code: String, val displayName: String) {
    SPACE_HORIZON("SPACE_HORIZON", "Space & Mountain HUD"),
    FLOWING_WAVES("FLOWING_WAVES", "Silver Flowing Waves"),
    CYBER_GRID("CYBER_GRID", "Cyber City Skyline"),
    PALACE_LATTICE("PALACE_LATTICE", "Imperial Palace Lattice"),
    PRISMATIC_GLASS("PRISMATIC_GLASS", "Iridescent Prism Aura"),
    TACTICAL_HEX("TACTICAL_HEX", "Tactical Crimson Hex"),
    DIGITAL_FOREST("DIGITAL_FOREST", "Biometric Digital Forest"),
    NORTHERN_LIGHTS("NORTHERN_LIGHTS", "Northern Lights Sky"),
    DEEP_GALAXY("DEEP_GALAXY", "Deep Galaxy Starfield"),
    PLAIN_CLEAN("PLAIN_CLEAN", "Clean Minimal Surface")
}

enum class WallpaperOverride(val code: String, val displayName: String) {
    THEME_DEFAULT("THEME_DEFAULT", "Theme Default"),
    SPACE_HORIZON("SPACE_HORIZON", "Space & Earth HUD"),
    FLOWING_WAVES("FLOWING_WAVES", "Flowing Silk Waves"),
    CYBER_GRID("CYBER_GRID", "Cyber Grid"),
    AURORA_SKY("AURORA_SKY", "Northern Lights"),
    DEEP_GALAXY("DEEP_GALAXY", "Starfield Galaxy"),
    PLAIN_CLEAN("PLAIN_CLEAN", "Plain Minimal");

    companion object {
        fun fromCode(code: String?): WallpaperOverride {
            return entries.firstOrNull { it.code == code } ?: THEME_DEFAULT
        }
    }
}

enum class VisualizerStyle(val code: String, val displayName: String) {
    DUAL_WAVE("DUAL_WAVE", "Dual Spectrum Wave"),
    SPECTRUM_BARS("SPECTRUM_BARS", "Cyber Spectrum Bars"),
    ORBITAL_RIBBON("ORBITAL_RIBBON", "Aurora Silk Ribbon"),
    MINIMAL_SILK("MINIMAL_SILK", "Minimal Pulse Line");

    companion object {
        fun fromCode(code: String?): VisualizerStyle {
            return entries.firstOrNull { it.code == code } ?: DUAL_WAVE
        }
    }
}

enum class ChatBubbleStyle(val code: String, val displayName: String) {
    TECH_CUT("TECH_CUT", "Tech Chamfered Cut"),
    GLASS_PILL("GLASS_PILL", "Floating Glass Pill"),
    MINIMAL_LINE("MINIMAL_LINE", "Clean Editorial Line"),
    ROYAL_FRAME("ROYAL_FRAME", "Framed Crest Card");

    companion object {
        fun fromCode(code: String?): ChatBubbleStyle {
            return entries.firstOrNull { it.code == code } ?: TECH_CUT
        }
    }
}

enum class DashboardLayoutMode {
    CLASSIC_CENTER_HUD,
    MINIMAL_ZEN,
    CYBER_COMMAND_SPLIT,
    ROYAL_PAVILION,
    PRISM_FLOATING_DECK,
    TACTICAL_BATTLE_HUD,
    BOTANIC_BENTO,
    AURORA_FLOW,
    COSMIC_CONSTELLATION
}

enum class ButtonSurfaceStyle {
    HUD_BEVEL,
    MINIMAL_PILL,
    SHARP_CHAMFER,
    ORNATE_GOLD,
    IRIDESCENT_GLASS
}

enum class InterfaceDensity(
    val code: String,
    val displayName: String,
    val spacingScale: Float,
    val paddingScale: Float
) {
    COMPACT("COMPACT", "Compact", 0.80f, 0.82f),
    BALANCED("BALANCED", "Balanced", 1.0f, 1.0f),
    SPACIOUS("SPACIOUS", "Spacious", 1.20f, 1.18f);

    companion object {
        fun fromCode(code: String?): InterfaceDensity {
            return entries.firstOrNull { it.code == code } ?: BALANCED
        }
    }
}

enum class AccentOverride(
    val code: String,
    val displayName: String,
    val primaryColor: Color?,
    val secondaryColor: Color?
) {
    THEME_DEFAULT("THEME_DEFAULT", "Theme Default", null, null),
    ELECTRIC_CYAN("ELECTRIC_CYAN", "Cyan", Color(0xFF00E5FF), Color(0xFFFFD87D)),
    ROYAL_GOLD("ROYAL_GOLD", "Gold", Color(0xFFE5A93B), Color(0xFFFFE599)),
    NEON_PURPLE("NEON_PURPLE", "Purple", Color(0xFFC04DFF), Color(0xFF00F5D4)),
    CRIMSON_RED("CRIMSON_RED", "Crimson", Color(0xFFFF2E55), Color(0xFFFF8A3D)),
    EMERALD_GREEN("EMERALD_GREEN", "Emerald", Color(0xFF00E699), Color(0xFF8CFFDA)),
    AURORA_TEAL("AURORA_TEAL", "Aurora", Color(0xFF38BDF8), Color(0xFF4ADE80)),
    SILVER_CHROME("SILVER_CHROME", "Silver", Color(0xFFE2E8F0), Color(0xFF94A3B8));

    companion object {
        fun fromCode(code: String?): AccentOverride {
            return entries.firstOrNull { it.code == code } ?: THEME_DEFAULT
        }
    }
}

@Immutable
data class KhizrThemeCustomization(
    val themeId: KhizrThemeId = KhizrThemeId.CLASSIC_BLUE,
    val accentOverride: AccentOverride = AccentOverride.THEME_DEFAULT,
    val wallpaperOverride: WallpaperOverride = WallpaperOverride.THEME_DEFAULT,
    val bubbleStyleOverride: ChatBubbleStyle? = null,
    val visualizerStyleOverride: VisualizerStyle? = null,
    val fontScale: Float = 1.0f,
    val density: InterfaceDensity = InterfaceDensity.BALANCED,
    val preferLightSurface: Boolean = false,
    val reducedMotion: Boolean = false
) {
    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "themeId" to themeId.code,
        "accentOverride" to accentOverride.code,
        "wallpaperOverride" to wallpaperOverride.code,
        "bubbleStyleOverride" to bubbleStyleOverride?.code,
        "visualizerStyleOverride" to visualizerStyleOverride?.code,
        "fontScale" to fontScale.coerceIn(0.85f, 1.25f).toDouble(),
        "density" to density.code,
        "preferLightSurface" to preferLightSurface,
        "reducedMotion" to reducedMotion
    )

    companion object {
        fun fromFirestoreMap(map: Map<String, Any?>?): KhizrThemeCustomization {
            if (map == null) return KhizrThemeCustomization()
            val themeId = KhizrThemeId.fromCode(map["themeId"] as? String)
            val accent = AccentOverride.fromCode(map["accentOverride"] as? String)
            val wallpaper = WallpaperOverride.fromCode(map["wallpaperOverride"] as? String)
            val bubble = (map["bubbleStyleOverride"] as? String)?.let { code ->
                ChatBubbleStyle.entries.firstOrNull { it.code == code }
            }
            val vis = (map["visualizerStyleOverride"] as? String)?.let { code ->
                VisualizerStyle.entries.firstOrNull { it.code == code }
            }
            val fontScale = ((map["fontScale"] as? Number)?.toFloat() ?: 1.0f).coerceIn(0.85f, 1.25f)
            val density = InterfaceDensity.fromCode(map["density"] as? String)
            val light = (map["preferLightSurface"] as? Boolean) ?: false
            val reduced = (map["reducedMotion"] as? Boolean) ?: false
            return KhizrThemeCustomization(
                themeId = themeId,
                accentOverride = accent,
                wallpaperOverride = wallpaper,
                bubbleStyleOverride = bubble,
                visualizerStyleOverride = vis,
                fontScale = fontScale,
                density = density,
                preferLightSurface = light && themeId.supportsLightMode,
                reducedMotion = reduced
            )
        }
    }
}

@Immutable
data class KhizrEntitlementState(
    val tier: String = "NONE",
    val premiumThemesUnlocked: Boolean = false,
    val unlockedThemeIds: Set<KhizrThemeId> = emptySet(),
    val isLoading: Boolean = false,
    val source: String = "server_default",
    val errorMessage: String? = null,
    val planCode: String = "NONE",
    val status: String = "SUBSCRIPTION_REQUIRED",
    val purchasedAtMillis: Long? = null,
    val expiresAtMillis: Long? = null,
    val isLifetime: Boolean = false,
    val isOwner: Boolean = false,
    val usageUsed: Int = 0,
    /**
     * Null when no approved credit allowance has been configured on the server (or when
     * [isUnlimitedCredits] is true for the Owner account). Never invent unapproved defaults.
     */
    val usageLimit: Int? = null,
    val isUnlimitedCredits: Boolean = false,
    val creditAllowancePending: Boolean = true,
    val lifetimeCreditPolicy: String = "PENDING_APPROVAL",
    val paymentIntegrationStatus: String = "PENDING",
    val maxDevices: Int = 1,
    val activeDeviceCount: Int = 1,
    val isOfflineFallback: Boolean = false
) {
    val isOwnerVerified: Boolean
        get() = isOwner && source == "firestore_owner"

    val isSuspendedOrPastDue: Boolean
        get() = !isOwner && status.uppercase() in setOf("SUSPENDED", "PAST_DUE", "UNPAID", "PAUSED")

    val remainingCredits: Int?
        get() {
            if (isOwner || isUnlimitedCredits) return null
            val limit = usageLimit ?: return null
            return (limit - usageUsed).coerceAtLeast(0)
        }

    val hasActivePaidPlan: Boolean
        get() = isOwner || (!isExpired && (
            isLifetime ||
                planCode.uppercase() in setOf("MONTHLY", "YEARLY", "LIFETIME") ||
                tier.uppercase() in setOf("PREMIUM", "PRO", "VIP", "FOUNDER", "MONTHLY", "YEARLY", "LIFETIME")
            ))

    val isCreditsExhausted: Boolean
        get() {
            if (isOwner || isUnlimitedCredits) return false
            val limit = usageLimit ?: return false
            return limit > 0 && usageUsed >= limit
        }

    val aiOperationsPaused: Boolean
        get() = !isOwner && isCreditsExhausted

    val aiPauseReason: String?
        get() = if (aiOperationsPaused) {
            val limit = usageLimit ?: 0
            "KHIZR AI operations are paused because your server credit allowance ($usageUsed / $limit) is exhausted. Sync your subscription or wait for credit renewal/top-up once payment integration is enabled."
        } else {
            null
        }

    val isExpired: Boolean
        get() {
            if (isOwner) return false
            val upperStatus = status.uppercase()
            if (upperStatus == "REVOKED" || upperStatus in setOf("SUSPENDED", "PAST_DUE", "UNPAID", "PAUSED")) return true
            if (isLifetime) return false
            if (upperStatus == "EXPIRED" || upperStatus == "CANCELLED" || upperStatus == "CANCELED") {
                return true
            }
            return expiresAtMillis != null &&
                expiresAtMillis <= System.currentTimeMillis() &&
                planCode.uppercase() !in setOf("NONE", "FREE")
        }

    fun isThemeUnlocked(themeId: KhizrThemeId): Boolean {
        if (isOwner) return true
        if (!themeId.isPremium) return true
        if (isExpired) return false
        return premiumThemesUnlocked || unlockedThemeIds.contains(themeId)
    }

    fun resolvedActiveTheme(requested: KhizrThemeId): KhizrThemeId {
        return if (isThemeUnlocked(requested)) requested else KhizrThemeId.CLASSIC_BLUE
    }
}

@Immutable
data class KhizrThemeSpec(
    val themeId: KhizrThemeId,
    val displayName: String,
    val tagline: String,
    val tier: ThemeTier,
    val isLight: Boolean,
    val reducedMotion: Boolean,
    val coreStyle: CoreGeometryStyle,
    val backgroundStyle: BackgroundArtworkStyle,
    val layoutMode: DashboardLayoutMode,
    val bubbleStyle: ChatBubbleStyle,
    val visualizerStyle: VisualizerStyle,
    val buttonStyle: ButtonSurfaceStyle,
    val density: InterfaceDensity,
    val fontScale: Float,
    val voidBackground: Color,
    val surfacePrimary: Color,
    val surfaceElevated: Color,
    val surfaceContainer: Color,
    val navChromeColor: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val tertiaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val onPrimaryAccent: Color,
    val onSecondaryAccent: Color,
    val borderSubtle: Color,
    val borderBright: Color,
    val successColor: Color,
    val warningColor: Color,
    val errorColor: Color,
    val errorContainerColor: Color,
    val coreWarmColor: Color,
    val coreCoolColor: Color,
    val cardCornerRadius: Dp,
    val tileCornerRadius: Dp,
    val buttonCornerRadius: Dp,
    val useCutCorners: Boolean,
    val typography: Typography
) {
    val cardShape: Shape
        get() = if (useCutCorners) CutCornerShape(cardCornerRadius) else RoundedCornerShape(cardCornerRadius)

    val tileShape: Shape
        get() = if (useCutCorners) CutCornerShape(tileCornerRadius) else RoundedCornerShape(tileCornerRadius)

    val buttonShape: Shape
        get() = when (buttonStyle) {
            ButtonSurfaceStyle.MINIMAL_PILL, ButtonSurfaceStyle.IRIDESCENT_GLASS -> RoundedCornerShape(50)
            ButtonSurfaceStyle.SHARP_CHAMFER -> CutCornerShape(buttonCornerRadius)
            ButtonSurfaceStyle.ORNATE_GOLD -> RoundedCornerShape(10.dp)
            ButtonSurfaceStyle.HUD_BEVEL -> RoundedCornerShape(buttonCornerRadius)
        }

    val sectionGap: Dp get() = (14f * density.spacingScale).dp
    val cardPad: Dp get() = (14f * density.paddingScale).dp

    fun toMaterialColorScheme(): ColorScheme {
        return if (isLight) {
            lightColorScheme(
                primary = primaryAccent,
                onPrimary = onPrimaryAccent,
                primaryContainer = surfaceElevated,
                onPrimaryContainer = textPrimary,
                secondary = secondaryAccent,
                onSecondary = onSecondaryAccent,
                secondaryContainer = surfaceContainer,
                onSecondaryContainer = textPrimary,
                tertiary = tertiaryAccent,
                onTertiary = onPrimaryAccent,
                background = voidBackground,
                onBackground = textPrimary,
                surface = surfacePrimary,
                onSurface = textPrimary,
                surfaceVariant = surfaceContainer,
                onSurfaceVariant = textSecondary,
                surfaceContainerLowest = voidBackground,
                surfaceContainerLow = surfacePrimary,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceElevated,
                surfaceContainerHighest = surfaceElevated,
                outline = borderSubtle,
                outlineVariant = textMuted,
                error = errorColor,
                onError = Color.White,
                errorContainer = errorContainerColor,
                onErrorContainer = errorColor
            )
        } else {
            darkColorScheme(
                primary = primaryAccent,
                onPrimary = onPrimaryAccent,
                primaryContainer = surfaceElevated,
                onPrimaryContainer = textPrimary,
                secondary = secondaryAccent,
                onSecondary = onSecondaryAccent,
                secondaryContainer = surfaceContainer,
                onSecondaryContainer = textPrimary,
                tertiary = tertiaryAccent,
                onTertiary = onPrimaryAccent,
                background = voidBackground,
                onBackground = textPrimary,
                surface = surfacePrimary,
                onSurface = textPrimary,
                surfaceVariant = surfaceContainer,
                onSurfaceVariant = textSecondary,
                surfaceContainerLowest = voidBackground,
                surfaceContainerLow = surfacePrimary,
                surfaceContainer = surfaceContainer,
                surfaceContainerHigh = surfaceElevated,
                surfaceContainerHighest = surfaceElevated,
                outline = borderSubtle,
                outlineVariant = textMuted,
                error = errorColor,
                onError = Color.White,
                errorContainer = errorContainerColor,
                onErrorContainer = textPrimary
            )
        }
    }

    fun toMaterialShapes(): Shapes {
        return if (useCutCorners) {
            Shapes(
                extraSmall = CutCornerShape(4.dp),
                small = CutCornerShape(8.dp),
                medium = CutCornerShape(cardCornerRadius),
                large = CutCornerShape(cardCornerRadius + 4.dp),
                extraLarge = CutCornerShape(cardCornerRadius + 8.dp)
            )
        } else {
            Shapes(
                extraSmall = RoundedCornerShape(6.dp),
                small = RoundedCornerShape(tileCornerRadius * 0.7f),
                medium = RoundedCornerShape(cardCornerRadius),
                large = RoundedCornerShape(cardCornerRadius + 4.dp),
                extraLarge = RoundedCornerShape(cardCornerRadius + 10.dp)
            )
        }
    }
}
