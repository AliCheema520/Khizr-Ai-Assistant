package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Handcrafted catalog of all 9 structurally distinct KHIZR themes (3 Free, 6 Premium).
 * Each theme defines unique AI Core geometry, background art, dashboard arrangement,
 * chat bubble geometry, voice visualizer style, button surface, corner grammar, and font pairing.
 */
object KhizrThemeCatalog {

    val allThemes: List<KhizrThemeSpec> by lazy {
        KhizrThemeId.entries.map { resolveSpec(KhizrThemeCustomization(themeId = it)) }
    }

    fun baseSpecFor(themeId: KhizrThemeId, preferLight: Boolean = false): KhizrThemeSpec {
        return resolveSpec(
            KhizrThemeCustomization(
                themeId = themeId,
                preferLightSurface = preferLight && themeId.supportsLightMode
            )
        )
    }

    fun resolveSpec(customization: KhizrThemeCustomization): KhizrThemeSpec {
        val themeId = customization.themeId
        val isLight = customization.preferLightSurface && themeId.supportsLightMode

        val preset = when (themeId) {
            KhizrThemeId.CLASSIC_BLUE -> KhizrThemeSpec(
                themeId = KhizrThemeId.CLASSIC_BLUE,
                displayName = themeId.displayName,
                tagline = themeId.tagline,
                tier = themeId.tier,
                isLight = false,
                reducedMotion = customization.reducedMotion,
                coreStyle = CoreGeometryStyle.ORBITAL_HUD,
                backgroundStyle = BackgroundArtworkStyle.SPACE_HORIZON,
                layoutMode = DashboardLayoutMode.CLASSIC_CENTER_HUD,
                bubbleStyle = ChatBubbleStyle.TECH_CUT,
                visualizerStyle = VisualizerStyle.DUAL_WAVE,
                buttonStyle = ButtonSurfaceStyle.HUD_BEVEL,
                density = customization.density,
                fontScale = customization.fontScale,
                voidBackground = Color(0xFF03070F),
                surfacePrimary = Color(0xFF071122),
                surfaceElevated = Color(0xFF102340),
                surfaceContainer = Color(0xFF0C1A30),
                navChromeColor = Color(0xFF061020),
                primaryAccent = Color(0xFF00E5FF),
                secondaryAccent = Color(0xFFE5A93B),
                tertiaryAccent = Color(0xFF00FFB3),
                textPrimary = Color(0xFFF0F6FF),
                textSecondary = Color(0xFFA9BCD6),
                textMuted = Color(0xFF6B85A6),
                onPrimaryAccent = Color(0xFF03070F),
                onSecondaryAccent = Color(0xFF03070F),
                borderSubtle = Color(0x4500E5FF),
                borderBright = Color(0xCCFFD87D),
                successColor = Color(0xFF00FFB3),
                warningColor = Color(0xFFFFB74D),
                errorColor = Color(0xFFFF5268),
                errorContainerColor = Color(0xFF3A121C),
                coreWarmColor = Color(0xFFE5A93B),
                coreCoolColor = Color(0xFF00E5FF),
                cardCornerRadius = 18.dp,
                tileCornerRadius = 16.dp,
                buttonCornerRadius = 14.dp,
                useCutCorners = false,
                typography = buildThemeTypography(
                    displayFamily = OrbitronFontFamily,
                    headingFamily = SpaceGroteskFontFamily,
                    bodyFamily = PlusJakartaSansFontFamily,
                    fontScale = customization.fontScale,
                    displayTracking = 2.0f
                )
            )

            KhizrThemeId.MIDNIGHT_BLACK -> if (isLight) {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.MIDNIGHT_BLACK,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = true,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.MONOCHROME_WAVE,
                    backgroundStyle = BackgroundArtworkStyle.FLOWING_WAVES,
                    layoutMode = DashboardLayoutMode.MINIMAL_ZEN,
                    bubbleStyle = ChatBubbleStyle.MINIMAL_LINE,
                    visualizerStyle = VisualizerStyle.MINIMAL_SILK,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFFF6F7F9),
                    surfacePrimary = Color(0xFFFFFFFF),
                    surfaceElevated = Color(0xFFEAECEF),
                    surfaceContainer = Color(0xFFF0F2F5),
                    navChromeColor = Color(0xFFFAFAFB),
                    primaryAccent = Color(0xFF14161A),
                    secondaryAccent = Color(0xFF525866),
                    tertiaryAccent = Color(0xFF2B6CB0),
                    textPrimary = Color(0xFF0E1014),
                    textSecondary = Color(0xFF454B57),
                    textMuted = Color(0xFF717887),
                    onPrimaryAccent = Color(0xFFFFFFFF),
                    onSecondaryAccent = Color(0xFFFFFFFF),
                    borderSubtle = Color(0x2814161A),
                    borderBright = Color(0x8814161A),
                    successColor = Color(0xFF0F766E),
                    warningColor = Color(0xFFB45309),
                    errorColor = Color(0xFFDC2626),
                    errorContainerColor = Color(0xFFFEE2E2),
                    coreWarmColor = Color(0xFF4A505C),
                    coreCoolColor = Color(0xFF14161A),
                    cardCornerRadius = 24.dp,
                    tileCornerRadius = 22.dp,
                    buttonCornerRadius = 28.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = OutfitFontFamily,
                        headingFamily = OutfitFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 0.6f
                    )
                )
            } else {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.MIDNIGHT_BLACK,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = false,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.MONOCHROME_WAVE,
                    backgroundStyle = BackgroundArtworkStyle.FLOWING_WAVES,
                    layoutMode = DashboardLayoutMode.MINIMAL_ZEN,
                    bubbleStyle = ChatBubbleStyle.MINIMAL_LINE,
                    visualizerStyle = VisualizerStyle.MINIMAL_SILK,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFF050506),
                    surfacePrimary = Color(0xFF0D0E10),
                    surfaceElevated = Color(0xFF1A1C20),
                    surfaceContainer = Color(0xFF131518),
                    navChromeColor = Color(0xFF090A0C),
                    primaryAccent = Color(0xFFF1F5F9),
                    secondaryAccent = Color(0xFF94A3B8),
                    tertiaryAccent = Color(0xFFCBD5E1),
                    textPrimary = Color(0xFFF8FAFC),
                    textSecondary = Color(0xFFB0B8C4),
                    textMuted = Color(0xFF6E7785),
                    onPrimaryAccent = Color(0xFF050506),
                    onSecondaryAccent = Color(0xFF050506),
                    borderSubtle = Color(0x30E2E8F0),
                    borderBright = Color(0xB8F8FAFC),
                    successColor = Color(0xFF4ADE80),
                    warningColor = Color(0xFFFBBF24),
                    errorColor = Color(0xFFFF6B6B),
                    errorContainerColor = Color(0xFF331115),
                    coreWarmColor = Color(0xFF94A3B8),
                    coreCoolColor = Color(0xFFF1F5F9),
                    cardCornerRadius = 24.dp,
                    tileCornerRadius = 22.dp,
                    buttonCornerRadius = 28.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = OutfitFontFamily,
                        headingFamily = OutfitFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 0.6f
                    )
                )
            }

            KhizrThemeId.NEON_PURPLE -> KhizrThemeSpec(
                themeId = KhizrThemeId.NEON_PURPLE,
                displayName = themeId.displayName,
                tagline = themeId.tagline,
                tier = themeId.tier,
                isLight = false,
                reducedMotion = customization.reducedMotion,
                coreStyle = CoreGeometryStyle.CYBER_CRYSTAL,
                backgroundStyle = BackgroundArtworkStyle.CYBER_GRID,
                layoutMode = DashboardLayoutMode.CYBER_COMMAND_SPLIT,
                bubbleStyle = ChatBubbleStyle.TECH_CUT,
                visualizerStyle = VisualizerStyle.SPECTRUM_BARS,
                buttonStyle = ButtonSurfaceStyle.SHARP_CHAMFER,
                density = customization.density,
                fontScale = customization.fontScale,
                voidBackground = Color(0xFF090414),
                surfacePrimary = Color(0xFF130926),
                surfaceElevated = Color(0xFF211142),
                surfaceContainer = Color(0xFF1A0D35),
                navChromeColor = Color(0xFF0F0620),
                primaryAccent = Color(0xFFD946EF),
                secondaryAccent = Color(0xFF22D3EE),
                tertiaryAccent = Color(0xFFA855F7),
                textPrimary = Color(0xFFFAF5FF),
                textSecondary = Color(0xFFD8B4FE),
                textMuted = Color(0xFF9D7CC9),
                onPrimaryAccent = Color(0xFF090414),
                onSecondaryAccent = Color(0xFF090414),
                borderSubtle = Color(0x52D946EF),
                borderBright = Color(0xCC22D3EE),
                successColor = Color(0xFF2DD4BF),
                warningColor = Color(0xFFFACC15),
                errorColor = Color(0xFFFB7185),
                errorContainerColor = Color(0xFF3F0F24),
                coreWarmColor = Color(0xFFD946EF),
                coreCoolColor = Color(0xFF22D3EE),
                cardCornerRadius = 14.dp,
                tileCornerRadius = 12.dp,
                buttonCornerRadius = 10.dp,
                useCutCorners = true,
                typography = buildThemeTypography(
                    displayFamily = RajdhaniFontFamily,
                    headingFamily = Exo2FontFamily,
                    bodyFamily = PlusJakartaSansFontFamily,
                    fontScale = customization.fontScale,
                    displayTracking = 2.2f
                )
            )

            KhizrThemeId.ROYAL_GOLD -> if (isLight) {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.ROYAL_GOLD,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = true,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.ROYAL_CROWN_ORB,
                    backgroundStyle = BackgroundArtworkStyle.PALACE_LATTICE,
                    layoutMode = DashboardLayoutMode.ROYAL_PAVILION,
                    bubbleStyle = ChatBubbleStyle.ROYAL_FRAME,
                    visualizerStyle = VisualizerStyle.DUAL_WAVE,
                    buttonStyle = ButtonSurfaceStyle.ORNATE_GOLD,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFFFBF7EE),
                    surfacePrimary = Color(0xFFFFFDF8),
                    surfaceElevated = Color(0xFFF4EAD2),
                    surfaceContainer = Color(0xFFF7F0DF),
                    navChromeColor = Color(0xFFF7F1E2),
                    primaryAccent = Color(0xFF9C6912),
                    secondaryAccent = Color(0xFFC58A1E),
                    tertiaryAccent = Color(0xFF6B4208),
                    textPrimary = Color(0xFF241A08),
                    textSecondary = Color(0xFF5A4520),
                    textMuted = Color(0xFF846B3C),
                    onPrimaryAccent = Color(0xFFFFFFFF),
                    onSecondaryAccent = Color(0xFF1F1605),
                    borderSubtle = Color(0x45B37E18),
                    borderBright = Color(0xCC9C6912),
                    successColor = Color(0xFF15803D),
                    warningColor = Color(0xFFB45309),
                    errorColor = Color(0xFFB91C1C),
                    errorContainerColor = Color(0xFFFEE2E2),
                    coreWarmColor = Color(0xFFC58A1E),
                    coreCoolColor = Color(0xFF8B5A0B),
                    cardCornerRadius = 12.dp,
                    tileCornerRadius = 12.dp,
                    buttonCornerRadius = 10.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = CinzelFontFamily,
                        headingFamily = CormorantFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 1.6f
                    )
                )
            } else {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.ROYAL_GOLD,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = false,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.ROYAL_CROWN_ORB,
                    backgroundStyle = BackgroundArtworkStyle.PALACE_LATTICE,
                    layoutMode = DashboardLayoutMode.ROYAL_PAVILION,
                    bubbleStyle = ChatBubbleStyle.ROYAL_FRAME,
                    visualizerStyle = VisualizerStyle.DUAL_WAVE,
                    buttonStyle = ButtonSurfaceStyle.ORNATE_GOLD,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFF0B0804),
                    surfacePrimary = Color(0xFF161108),
                    surfaceElevated = Color(0xFF281F10),
                    surfaceContainer = Color(0xFF1F170B),
                    navChromeColor = Color(0xFF120D06),
                    primaryAccent = Color(0xFFF2C15A),
                    secondaryAccent = Color(0xFFFFE599),
                    tertiaryAccent = Color(0xFFD97706),
                    textPrimary = Color(0xFFFFF8E8),
                    textSecondary = Color(0xFFE0C896),
                    textMuted = Color(0xFF9F8859),
                    onPrimaryAccent = Color(0xFF140D02),
                    onSecondaryAccent = Color(0xFF140D02),
                    borderSubtle = Color(0x52E5A93B),
                    borderBright = Color(0xDDF2C15A),
                    successColor = Color(0xFF34D399),
                    warningColor = Color(0xFFFBBF24),
                    errorColor = Color(0xFFF87171),
                    errorContainerColor = Color(0xFF3F1616),
                    coreWarmColor = Color(0xFFFFD87D),
                    coreCoolColor = Color(0xFFD99126),
                    cardCornerRadius = 12.dp,
                    tileCornerRadius = 12.dp,
                    buttonCornerRadius = 10.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = CinzelFontFamily,
                        headingFamily = CormorantFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 1.6f
                    )
                )
            }

            KhizrThemeId.HOLOGRAPHIC -> KhizrThemeSpec(
                themeId = KhizrThemeId.HOLOGRAPHIC,
                displayName = themeId.displayName,
                tagline = themeId.tagline,
                tier = themeId.tier,
                isLight = false,
                reducedMotion = customization.reducedMotion,
                coreStyle = CoreGeometryStyle.HOLOGRAPHIC_PRISM,
                backgroundStyle = BackgroundArtworkStyle.PRISMATIC_GLASS,
                layoutMode = DashboardLayoutMode.PRISM_FLOATING_DECK,
                bubbleStyle = ChatBubbleStyle.GLASS_PILL,
                visualizerStyle = VisualizerStyle.ORBITAL_RIBBON,
                buttonStyle = ButtonSurfaceStyle.IRIDESCENT_GLASS,
                density = customization.density,
                fontScale = customization.fontScale,
                voidBackground = Color(0xFF060C18),
                surfacePrimary = Color(0xFF0D182C),
                surfaceElevated = Color(0xFF192B4A),
                surfaceContainer = Color(0xFF12213B),
                navChromeColor = Color(0xFF0A1426),
                primaryAccent = Color(0xFF38BDF8),
                secondaryAccent = Color(0xFFF472B6),
                tertiaryAccent = Color(0xFFA78BFA),
                textPrimary = Color(0xFFF0FDFF),
                textSecondary = Color(0xFFC4E5F5),
                textMuted = Color(0xFF83ABC7),
                onPrimaryAccent = Color(0xFF04101C),
                onSecondaryAccent = Color(0xFF1B0714),
                borderSubtle = Color(0x5238BDF8),
                borderBright = Color(0xCCF472B6),
                successColor = Color(0xFF2DD4BF),
                warningColor = Color(0xFFFDE047),
                errorColor = Color(0xFFFB7185),
                errorContainerColor = Color(0xFF3B1325),
                coreWarmColor = Color(0xFFF472B6),
                coreCoolColor = Color(0xFF38BDF8),
                cardCornerRadius = 22.dp,
                tileCornerRadius = 20.dp,
                buttonCornerRadius = 24.dp,
                useCutCorners = false,
                typography = buildThemeTypography(
                    displayFamily = Exo2FontFamily,
                    headingFamily = SpaceGroteskFontFamily,
                    bodyFamily = PlusJakartaSansFontFamily,
                    fontScale = customization.fontScale,
                    displayTracking = 1.4f
                )
            )

            KhizrThemeId.CRIMSON_CORE -> KhizrThemeSpec(
                themeId = KhizrThemeId.CRIMSON_CORE,
                displayName = themeId.displayName,
                tagline = themeId.tagline,
                tier = themeId.tier,
                isLight = false,
                reducedMotion = customization.reducedMotion,
                coreStyle = CoreGeometryStyle.CRIMSON_TURBINE,
                backgroundStyle = BackgroundArtworkStyle.TACTICAL_HEX,
                layoutMode = DashboardLayoutMode.TACTICAL_BATTLE_HUD,
                bubbleStyle = ChatBubbleStyle.TECH_CUT,
                visualizerStyle = VisualizerStyle.SPECTRUM_BARS,
                buttonStyle = ButtonSurfaceStyle.SHARP_CHAMFER,
                density = customization.density,
                fontScale = customization.fontScale,
                voidBackground = Color(0xFF0B0305),
                surfacePrimary = Color(0xFF17070B),
                surfaceElevated = Color(0xFF2A0D14),
                surfaceContainer = Color(0xFF200A0F),
                navChromeColor = Color(0xFF130508),
                primaryAccent = Color(0xFFFF2E55),
                secondaryAccent = Color(0xFFFF7A33),
                tertiaryAccent = Color(0xFFFFC145),
                textPrimary = Color(0xFFFFF5F7),
                textSecondary = Color(0xFFF2B8C2),
                textMuted = Color(0xFFB36D7A),
                onPrimaryAccent = Color(0xFF0B0305),
                onSecondaryAccent = Color(0xFF1A0502),
                borderSubtle = Color(0x55FF2E55),
                borderBright = Color(0xDDFF7A33),
                successColor = Color(0xFF34D399),
                warningColor = Color(0xFFFFC145),
                errorColor = Color(0xFFFF4D6D),
                errorContainerColor = Color(0xFF4A0D19),
                coreWarmColor = Color(0xFFFF7A33),
                coreCoolColor = Color(0xFFFF2E55),
                cardCornerRadius = 12.dp,
                tileCornerRadius = 10.dp,
                buttonCornerRadius = 8.dp,
                useCutCorners = true,
                typography = buildThemeTypography(
                    displayFamily = RajdhaniFontFamily,
                    headingFamily = RajdhaniFontFamily,
                    bodyFamily = PlusJakartaSansFontFamily,
                    fontScale = customization.fontScale,
                    displayTracking = 2.4f
                )
            )

            KhizrThemeId.EMERALD_ELITE -> if (isLight) {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.EMERALD_ELITE,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = true,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.EMERALD_LOTUS,
                    backgroundStyle = BackgroundArtworkStyle.DIGITAL_FOREST,
                    layoutMode = DashboardLayoutMode.BOTANIC_BENTO,
                    bubbleStyle = ChatBubbleStyle.GLASS_PILL,
                    visualizerStyle = VisualizerStyle.ORBITAL_RIBBON,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFFF1FAF5),
                    surfacePrimary = Color(0xFFFFFFFF),
                    surfaceElevated = Color(0xFFDDF3E6),
                    surfaceContainer = Color(0xFFE7F6EE),
                    navChromeColor = Color(0xFFF5FCF8),
                    primaryAccent = Color(0xFF047857),
                    secondaryAccent = Color(0xFF0D9488),
                    tertiaryAccent = Color(0xFF65A30D),
                    textPrimary = Color(0xFF06261C),
                    textSecondary = Color(0xFF285544),
                    textMuted = Color(0xFF568371),
                    onPrimaryAccent = Color(0xFFFFFFFF),
                    onSecondaryAccent = Color(0xFFFFFFFF),
                    borderSubtle = Color(0x36047857),
                    borderBright = Color(0x99047857),
                    successColor = Color(0xFF047857),
                    warningColor = Color(0xFFB45309),
                    errorColor = Color(0xFFDC2626),
                    errorContainerColor = Color(0xFFFEE2E2),
                    coreWarmColor = Color(0xFF10B981),
                    coreCoolColor = Color(0xFF047857),
                    cardCornerRadius = 20.dp,
                    tileCornerRadius = 18.dp,
                    buttonCornerRadius = 24.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = OutfitFontFamily,
                        headingFamily = SpaceGroteskFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 1.0f
                    )
                )
            } else {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.EMERALD_ELITE,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = false,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.EMERALD_LOTUS,
                    backgroundStyle = BackgroundArtworkStyle.DIGITAL_FOREST,
                    layoutMode = DashboardLayoutMode.BOTANIC_BENTO,
                    bubbleStyle = ChatBubbleStyle.GLASS_PILL,
                    visualizerStyle = VisualizerStyle.ORBITAL_RIBBON,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFF03100B),
                    surfacePrimary = Color(0xFF071C14),
                    surfaceElevated = Color(0xFF0F3225),
                    surfaceContainer = Color(0xFF0B271C),
                    navChromeColor = Color(0xFF051710),
                    primaryAccent = Color(0xFF10E89E),
                    secondaryAccent = Color(0xFFA3E635),
                    tertiaryAccent = Color(0xFF2DD4BF),
                    textPrimary = Color(0xFFECFDF5),
                    textSecondary = Color(0xFFA7E3CA),
                    textMuted = Color(0xFF609C84),
                    onPrimaryAccent = Color(0xFF02120C),
                    onSecondaryAccent = Color(0xFF0B1402),
                    borderSubtle = Color(0x4510E89E),
                    borderBright = Color(0xCCA3E635),
                    successColor = Color(0xFF10E89E),
                    warningColor = Color(0xFFFBBF24),
                    errorColor = Color(0xFFFB7185),
                    errorContainerColor = Color(0xFF3A121C),
                    coreWarmColor = Color(0xFFA3E635),
                    coreCoolColor = Color(0xFF10E89E),
                    cardCornerRadius = 20.dp,
                    tileCornerRadius = 18.dp,
                    buttonCornerRadius = 24.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = OutfitFontFamily,
                        headingFamily = SpaceGroteskFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 1.0f
                    )
                )
            }

            KhizrThemeId.AURORA_DREAM -> if (isLight) {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.AURORA_DREAM,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = true,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.AURORA_RIBBON,
                    backgroundStyle = BackgroundArtworkStyle.NORTHERN_LIGHTS,
                    layoutMode = DashboardLayoutMode.AURORA_FLOW,
                    bubbleStyle = ChatBubbleStyle.GLASS_PILL,
                    visualizerStyle = VisualizerStyle.ORBITAL_RIBBON,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFFF2F8FC),
                    surfacePrimary = Color(0xFFFFFFFF),
                    surfaceElevated = Color(0xFFE0F2FE),
                    surfaceContainer = Color(0xFFE8F4FA),
                    navChromeColor = Color(0xFFF5FAFD),
                    primaryAccent = Color(0xFF0369A1),
                    secondaryAccent = Color(0xFF7C3AED),
                    tertiaryAccent = Color(0xFF059669),
                    textPrimary = Color(0xFF0F172A),
                    textSecondary = Color(0xFF334155),
                    textMuted = Color(0xFF64748B),
                    onPrimaryAccent = Color(0xFFFFFFFF),
                    onSecondaryAccent = Color(0xFFFFFFFF),
                    borderSubtle = Color(0x360284C7),
                    borderBright = Color(0x997C3AED),
                    successColor = Color(0xFF059669),
                    warningColor = Color(0xFFD97706),
                    errorColor = Color(0xFFE11D48),
                    errorContainerColor = Color(0xFFFFE4E6),
                    coreWarmColor = Color(0xFF7C3AED),
                    coreCoolColor = Color(0xFF0284C7),
                    cardCornerRadius = 26.dp,
                    tileCornerRadius = 22.dp,
                    buttonCornerRadius = 28.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = CormorantFontFamily,
                        headingFamily = OutfitFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 0.8f
                    )
                )
            } else {
                KhizrThemeSpec(
                    themeId = KhizrThemeId.AURORA_DREAM,
                    displayName = themeId.displayName,
                    tagline = themeId.tagline,
                    tier = themeId.tier,
                    isLight = false,
                    reducedMotion = customization.reducedMotion,
                    coreStyle = CoreGeometryStyle.AURORA_RIBBON,
                    backgroundStyle = BackgroundArtworkStyle.NORTHERN_LIGHTS,
                    layoutMode = DashboardLayoutMode.AURORA_FLOW,
                    bubbleStyle = ChatBubbleStyle.GLASS_PILL,
                    visualizerStyle = VisualizerStyle.ORBITAL_RIBBON,
                    buttonStyle = ButtonSurfaceStyle.MINIMAL_PILL,
                    density = customization.density,
                    fontScale = customization.fontScale,
                    voidBackground = Color(0xFF050B16),
                    surfacePrimary = Color(0xFF0B1628),
                    surfaceElevated = Color(0xFF152946),
                    surfaceContainer = Color(0xFF102038),
                    navChromeColor = Color(0xFF081222),
                    primaryAccent = Color(0xFF34E8B6),
                    secondaryAccent = Color(0xFF818CF8),
                    tertiaryAccent = Color(0xFF38BDF8),
                    textPrimary = Color(0xFFF0FDFB),
                    textSecondary = Color(0xFFB8DBE6),
                    textMuted = Color(0xFF739BB0),
                    onPrimaryAccent = Color(0xFF031915),
                    onSecondaryAccent = Color(0xFF0A0D24),
                    borderSubtle = Color(0x4534E8B6),
                    borderBright = Color(0xCC818CF8),
                    successColor = Color(0xFF34E8B6),
                    warningColor = Color(0xFFFBBF24),
                    errorColor = Color(0xFFFB7185),
                    errorContainerColor = Color(0xFF3A1220),
                    coreWarmColor = Color(0xFF818CF8),
                    coreCoolColor = Color(0xFF34E8B6),
                    cardCornerRadius = 26.dp,
                    tileCornerRadius = 22.dp,
                    buttonCornerRadius = 28.dp,
                    useCutCorners = false,
                    typography = buildThemeTypography(
                        displayFamily = CormorantFontFamily,
                        headingFamily = OutfitFontFamily,
                        bodyFamily = PlusJakartaSansFontFamily,
                        fontScale = customization.fontScale,
                        displayTracking = 0.8f
                    )
                )
            }

            KhizrThemeId.COSMIC_NEXUS -> KhizrThemeSpec(
                themeId = KhizrThemeId.COSMIC_NEXUS,
                displayName = themeId.displayName,
                tagline = themeId.tagline,
                tier = themeId.tier,
                isLight = false,
                reducedMotion = customization.reducedMotion,
                coreStyle = CoreGeometryStyle.COSMIC_CONSTELLATION,
                backgroundStyle = BackgroundArtworkStyle.DEEP_GALAXY,
                layoutMode = DashboardLayoutMode.COSMIC_CONSTELLATION,
                bubbleStyle = ChatBubbleStyle.ROYAL_FRAME,
                visualizerStyle = VisualizerStyle.DUAL_WAVE,
                buttonStyle = ButtonSurfaceStyle.HUD_BEVEL,
                density = customization.density,
                fontScale = customization.fontScale,
                voidBackground = Color(0xFF04030D),
                surfacePrimary = Color(0xFF0B0A1F),
                surfaceElevated = Color(0xFF17163B),
                surfaceContainer = Color(0xFF12102E),
                navChromeColor = Color(0xFF080718),
                primaryAccent = Color(0xFF60A5FA),
                secondaryAccent = Color(0xFFF59E0B),
                tertiaryAccent = Color(0xFFC084FC),
                textPrimary = Color(0xFFF5F3FF),
                textSecondary = Color(0xFFC7D2FE),
                textMuted = Color(0xFF818CF8),
                onPrimaryAccent = Color(0xFF05081A),
                onSecondaryAccent = Color(0xFF1A1002),
                borderSubtle = Color(0x4D60A5FA),
                borderBright = Color(0xCCF59E0B),
                successColor = Color(0xFF34D399),
                warningColor = Color(0xFFF59E0B),
                errorColor = Color(0xFFF43F5E),
                errorContainerColor = Color(0xFF3B0E1D),
                coreWarmColor = Color(0xFFF59E0B),
                coreCoolColor = Color(0xFF60A5FA),
                cardCornerRadius = 20.dp,
                tileCornerRadius = 18.dp,
                buttonCornerRadius = 16.dp,
                useCutCorners = false,
                typography = buildThemeTypography(
                    displayFamily = OrbitronFontFamily,
                    headingFamily = Exo2FontFamily,
                    bodyFamily = PlusJakartaSansFontFamily,
                    fontScale = customization.fontScale,
                    displayTracking = 2.3f
                )
            )
        }

        // Apply user customization overrides cleanly
        val resolvedBg = when (customization.wallpaperOverride) {
            WallpaperOverride.THEME_DEFAULT -> preset.backgroundStyle
            WallpaperOverride.SPACE_HORIZON -> BackgroundArtworkStyle.SPACE_HORIZON
            WallpaperOverride.FLOWING_WAVES -> BackgroundArtworkStyle.FLOWING_WAVES
            WallpaperOverride.CYBER_GRID -> BackgroundArtworkStyle.CYBER_GRID
            WallpaperOverride.AURORA_SKY -> BackgroundArtworkStyle.NORTHERN_LIGHTS
            WallpaperOverride.DEEP_GALAXY -> BackgroundArtworkStyle.DEEP_GALAXY
            WallpaperOverride.PLAIN_CLEAN -> BackgroundArtworkStyle.PLAIN_CLEAN
        }

        val resolvedPrimary = customization.accentOverride.primaryColor ?: preset.primaryAccent
        val resolvedSecondary = customization.accentOverride.secondaryColor ?: preset.secondaryAccent
        val resolvedBorderSubtle = if (customization.accentOverride == AccentOverride.THEME_DEFAULT) {
            preset.borderSubtle
        } else {
            resolvedPrimary.copy(alpha = 0.40f)
        }
        val resolvedBorderBright = if (customization.accentOverride == AccentOverride.THEME_DEFAULT) {
            preset.borderBright
        } else {
            resolvedSecondary.copy(alpha = 0.85f)
        }

        return preset.copy(
            backgroundStyle = resolvedBg,
            bubbleStyle = customization.bubbleStyleOverride ?: preset.bubbleStyle,
            visualizerStyle = customization.visualizerStyleOverride ?: preset.visualizerStyle,
            primaryAccent = resolvedPrimary,
            secondaryAccent = resolvedSecondary,
            coreCoolColor = customization.accentOverride.primaryColor ?: preset.coreCoolColor,
            coreWarmColor = customization.accentOverride.secondaryColor ?: preset.coreWarmColor,
            borderSubtle = resolvedBorderSubtle,
            borderBright = resolvedBorderBright,
            reducedMotion = customization.reducedMotion,
            density = customization.density,
            fontScale = customization.fontScale
        )
    }
}
