package com.example

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.ChatMessageEntity
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.AssistantStatus
import com.example.model.BuilderStudioState
import com.example.model.BuilderTargetType
import com.example.model.KhizrUserPreferences
import com.example.ui.KhizrUiState
import com.example.ui.components.KhizrVoiceCore
import com.example.ui.screens.BuilderStudioScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ThemeCustomizerScreen
import com.example.ui.theme.AccentOverride
import com.example.ui.theme.ChatBubbleStyle
import com.example.ui.theme.CoreGeometryStyle
import com.example.ui.theme.InterfaceDensity
import com.example.ui.theme.KhizrEntitlementState
import com.example.ui.theme.KhizrTheme
import com.example.ui.theme.KhizrThemeCatalog
import com.example.ui.theme.KhizrThemeCustomization
import com.example.ui.theme.KhizrThemeId
import com.example.ui.theme.ThemeTier
import com.example.ui.theme.VisualizerStyle
import com.example.ui.theme.WallpaperOverride
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.max
import kotlin.math.min

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrThemeSystemTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `catalog contains 9 structurally distinct themes with 3 free and 6 premium`() {
        val all = KhizrThemeCatalog.allThemes
        assertEquals(9, all.size)
        assertEquals(3, KhizrThemeId.freeThemes.size)
        assertEquals(6, KhizrThemeId.premiumThemes.size)

        assertEquals(
            setOf(KhizrThemeId.CLASSIC_BLUE, KhizrThemeId.MIDNIGHT_BLACK, KhizrThemeId.NEON_PURPLE),
            KhizrThemeId.freeThemes.toSet()
        )
        assertEquals(
            setOf(
                KhizrThemeId.ROYAL_GOLD,
                KhizrThemeId.HOLOGRAPHIC,
                KhizrThemeId.CRIMSON_CORE,
                KhizrThemeId.EMERALD_ELITE,
                KhizrThemeId.AURORA_DREAM,
                KhizrThemeId.COSMIC_NEXUS
            ),
            KhizrThemeId.premiumThemes.toSet()
        )

        // Structural differentiation checks: every theme must have a unique core, layout, and background
        assertEquals(9, all.map { it.coreStyle }.toSet().size)
        assertEquals(9, all.map { it.layoutMode }.toSet().size)
        assertEquals(9, all.map { it.backgroundStyle }.toSet().size)

        // Verify supported light-mode flags
        val lightCapable = KhizrThemeId.entries.filter { it.supportsLightMode }.toSet()
        assertEquals(
            setOf(
                KhizrThemeId.MIDNIGHT_BLACK,
                KhizrThemeId.ROYAL_GOLD,
                KhizrThemeId.EMERALD_ELITE,
                KhizrThemeId.AURORA_DREAM
            ),
            lightCapable
        )
    }

    @Test
    fun `all 9 dark specs and 4 light surface specs pass WCAG AA contrast thresholds`() {
        val specsToCheck = KhizrThemeId.entries.flatMap { id ->
            buildList {
                add(KhizrThemeCatalog.baseSpecFor(id, preferLight = false))
                if (id.supportsLightMode) {
                    add(KhizrThemeCatalog.baseSpecFor(id, preferLight = true))
                }
            }
        }

        specsToCheck.forEach { spec ->
            val scheme = spec.toMaterialColorScheme()
            val primaryOnSurface = contrastRatio(scheme.onSurface, scheme.surface)
            val primaryOnContainer = contrastRatio(spec.textPrimary, spec.surfaceContainer)
            val secondaryOnSurface = contrastRatio(spec.textSecondary, spec.surfacePrimary)
            val labelOnAccent = contrastRatio(scheme.onPrimary, scheme.primary)

            assertTrue(
                "${spec.displayName} (isLight=${spec.isLight}) onSurface contrast too low: $primaryOnSurface",
                primaryOnSurface >= 7.0
            )
            assertTrue(
                "${spec.displayName} (isLight=${spec.isLight}) container text contrast too low: $primaryOnContainer",
                primaryOnContainer >= 7.0
            )
            assertTrue(
                "${spec.displayName} (isLight=${spec.isLight}) secondary text contrast too low: $secondaryOnSurface",
                secondaryOnSurface >= 4.5
            )
            assertTrue(
                "${spec.displayName} (isLight=${spec.isLight}) onPrimary button contrast too low: $labelOnAccent",
                labelOnAccent >= 4.5
            )
        }
    }

    @Test
    fun `customization Firestore roundtrip clamps fontScale and guards unsupported light mode`() {
        val royalCustom = KhizrThemeCustomization(
            themeId = KhizrThemeId.ROYAL_GOLD,
            accentOverride = AccentOverride.ROYAL_GOLD,
            wallpaperOverride = WallpaperOverride.DEEP_GALAXY,
            bubbleStyleOverride = ChatBubbleStyle.ROYAL_FRAME,
            visualizerStyleOverride = VisualizerStyle.ORBITAL_RIBBON,
            fontScale = 1.9f, // should clamp to 1.25f
            density = InterfaceDensity.SPACIOUS,
            preferLightSurface = true,
            reducedMotion = true
        )
        val restored = KhizrThemeCustomization.fromFirestoreMap(royalCustom.toFirestoreMap())
        assertEquals(KhizrThemeId.ROYAL_GOLD, restored.themeId)
        assertEquals(AccentOverride.ROYAL_GOLD, restored.accentOverride)
        assertEquals(WallpaperOverride.DEEP_GALAXY, restored.wallpaperOverride)
        assertEquals(ChatBubbleStyle.ROYAL_FRAME, restored.bubbleStyleOverride)
        assertEquals(VisualizerStyle.ORBITAL_RIBBON, restored.visualizerStyleOverride)
        assertEquals(1.25f, restored.fontScale, 0.001f)
        assertEquals(InterfaceDensity.SPACIOUS, restored.density)
        assertTrue(restored.preferLightSurface)
        assertTrue(restored.reducedMotion)

        // Unsupported light mode theme (NEON_PURPLE) clears preferLightSurface automatically
        val neonLight = KhizrThemeCustomization.fromFirestoreMap(
            mapOf(
                "themeId" to KhizrThemeId.NEON_PURPLE.code,
                "fontScale" to 0.4,
                "preferLightSurface" to true
            )
        )
        assertEquals(KhizrThemeId.NEON_PURPLE, neonLight.themeId)
        assertEquals(0.85f, neonLight.fontScale, 0.001f)
        assertFalse(neonLight.preferLightSurface)
    }

    @Test
    fun `entitlement gating restricts premium themes for free accounts and persists per UID cleanly`() = runBlocking {
        val freeEntitlement = KhizrEntitlementState(tier = "FREE", premiumThemesUnlocked = false)
        assertTrue(freeEntitlement.isThemeUnlocked(KhizrThemeId.CLASSIC_BLUE))
        assertTrue(freeEntitlement.isThemeUnlocked(KhizrThemeId.MIDNIGHT_BLACK))
        assertTrue(freeEntitlement.isThemeUnlocked(KhizrThemeId.NEON_PURPLE))
        assertFalse(freeEntitlement.isThemeUnlocked(KhizrThemeId.ROYAL_GOLD))
        assertEquals(KhizrThemeId.CLASSIC_BLUE, freeEntitlement.resolvedActiveTheme(KhizrThemeId.ROYAL_GOLD))

        val singleUnlocked = KhizrEntitlementState(
            tier = "FREE",
            premiumThemesUnlocked = false,
            unlockedThemeIds = setOf(KhizrThemeId.COSMIC_NEXUS)
        )
        assertTrue(singleUnlocked.isThemeUnlocked(KhizrThemeId.COSMIC_NEXUS))
        assertFalse(singleUnlocked.isThemeUnlocked(KhizrThemeId.CRIMSON_CORE))

        val fullPremium = KhizrEntitlementState(tier = "PREMIUM", premiumThemesUnlocked = true)
        KhizrThemeId.entries.forEach { id ->
            assertTrue(fullPremium.isThemeUnlocked(id))
        }

        // Exact 3 free themes unlocked, 6 premium locked
        val unlockedForFree = KhizrThemeId.entries.filter { freeEntitlement.isThemeUnlocked(it) }
        assertEquals(
            setOf(KhizrThemeId.CLASSIC_BLUE, KhizrThemeId.MIDNIGHT_BLACK, KhizrThemeId.NEON_PURPLE),
            unlockedForFree.toSet()
        )

        // Owner account unlocks all 9 permanently even if status/expiresAtMillis look expired
        val ownerEntitlement = KhizrEntitlementState(
            tier = "OWNER",
            planCode = "OWNER",
            status = "EXPIRED",
            isOwner = true,
            isLifetime = false,
            expiresAtMillis = System.currentTimeMillis() - 60_000L,
            premiumThemesUnlocked = false
        )
        assertFalse(ownerEntitlement.isExpired)
        assertEquals(9, KhizrThemeId.entries.count { ownerEntitlement.isThemeUnlocked(it) })
        KhizrThemeId.entries.forEach { id ->
            assertEquals(id, ownerEntitlement.resolvedActiveTheme(id))
        }

        // Direct status-based lockouts on non-owner accounts
        listOf("EXPIRED", "REVOKED", "CANCELLED", "CANCELED").forEach { blocked ->
            val blockedEnt = KhizrEntitlementState(
                tier = "MONTHLY",
                planCode = "MONTHLY",
                status = blocked,
                premiumThemesUnlocked = true,
                isLifetime = blocked == "REVOKED"
            )
            assertTrue("Expected $blocked to be expired/locked", blockedEnt.isExpired)
            assertEquals(3, KhizrThemeId.entries.count { blockedEnt.isThemeUnlocked(it) })
            assertEquals(KhizrThemeId.CLASSIC_BLUE, blockedEnt.resolvedActiveTheme(KhizrThemeId.ROYAL_GOLD))
        }

        // Lifetime user stays unlocked permanently even with a past expiresAtMillis
        val lifetimeEntitlement = KhizrEntitlementState(
            tier = "LIFETIME",
            planCode = "LIFETIME",
            status = "LIFETIME_ACTIVE",
            isLifetime = true,
            expiresAtMillis = System.currentTimeMillis() - 86_400_000L,
            premiumThemesUnlocked = true
        )
        assertFalse(lifetimeEntitlement.isExpired)
        assertEquals(9, KhizrThemeId.entries.count { lifetimeEntitlement.isThemeUnlocked(it) })

        // Verify DataStore UID isolation for themes
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefsRepo = KhizrPreferencesRepository(context)
        prefsRepo.prepareUserSession("uid_theme_a")
        prefsRepo.saveThemeCustomization(
            KhizrThemeCustomization(
                themeId = KhizrThemeId.NEON_PURPLE,
                accentOverride = AccentOverride.NEON_PURPLE,
                reducedMotion = true
            )
        )
        assertEquals(KhizrThemeId.NEON_PURPLE, prefsRepo.preferencesFlow.first().themeCustomization.themeId)
        assertTrue(prefsRepo.preferencesFlow.first().themeCustomization.reducedMotion)

        // Switching to UID B resets User A's theme back to CLASSIC_BLUE
        prefsRepo.prepareUserSession("uid_theme_b")
        val uidBPrefs = prefsRepo.preferencesFlow.first()
        assertEquals(KhizrThemeId.CLASSIC_BLUE, uidBPrefs.themeCustomization.themeId)
        assertFalse(uidBPrefs.themeCustomization.reducedMotion)

        prefsRepo.clearSessionOnSignOut()
        assertEquals("", prefsRepo.preferencesFlow.first().activeUserId)
    }

    @Test
    fun `ThemeCustomizerScreen locks apply on previewed premium theme for free account and unlocks when entitled`() {
        val draftRoyal = KhizrThemeCustomization(themeId = KhizrThemeId.ROYAL_GOLD)
        var applied: KhizrThemeCustomization? = null

        composeTestRule.setContent {
            val spec = KhizrThemeCatalog.resolveSpec(draftRoyal)
            KhizrTheme(themeSpec = spec) {
                ThemeCustomizerScreen(
                    uiState = KhizrUiState(
                        entitlementState = KhizrEntitlementState(tier = "FREE", premiumThemesUnlocked = false),
                        previewThemeCustomization = draftRoyal
                    ),
                    onPreviewCustomization = {},
                    onCancelPreview = {},
                    onApplyCustomization = { applied = it },
                    onResetToDefaults = {},
                    onRefreshEntitlement = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Live Preview: Royal Gold").assertIsDisplayed()
        composeTestRule.onNodeWithTag("theme_apply_button").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("theme_apply_royal_gold").performScrollTo().assertIsNotEnabled()
        assertEquals(null, applied)
    }

    @Test
    fun `ThemeCustomizerScreen allows applying unlocked premium theme`() {
        val draftCosmic = KhizrThemeCustomization(themeId = KhizrThemeId.COSMIC_NEXUS)
        var applied: KhizrThemeCustomization? = null

        composeTestRule.setContent {
            val spec = KhizrThemeCatalog.resolveSpec(draftCosmic)
            KhizrTheme(themeSpec = spec) {
                ThemeCustomizerScreen(
                    uiState = KhizrUiState(
                        entitlementState = KhizrEntitlementState(tier = "PREMIUM", premiumThemesUnlocked = true),
                        previewThemeCustomization = draftCosmic
                    ),
                    onPreviewCustomization = {},
                    onCancelPreview = {},
                    onApplyCustomization = { applied = it },
                    onResetToDefaults = {},
                    onRefreshEntitlement = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("theme_apply_button").performScrollTo().assertIsEnabled().performClick()
        composeTestRule.waitForIdle()
        assertEquals(KhizrThemeId.COSMIC_NEXUS, applied?.themeId)
    }

    @Test
    fun `DashboardScreen adapts structural layouts across Classic, Cyber, Botanic Bento, and Light Midnight themes`() {
        val layoutCases = listOf(
            KhizrThemeCustomization(themeId = KhizrThemeId.CLASSIC_BLUE) to "Hello Sara!",
            KhizrThemeCustomization(themeId = KhizrThemeId.NEON_PURPLE) to "Cyber command ready",
            KhizrThemeCustomization(themeId = KhizrThemeId.EMERALD_ELITE, preferLightSurface = true) to "Neural Chat",
            KhizrThemeCustomization(themeId = KhizrThemeId.MIDNIGHT_BLACK, preferLightSurface = true) to "How can I assist you?"
        )

        val activeIndex = androidx.compose.runtime.mutableIntStateOf(0)
        composeTestRule.setContent {
            val currentCustom = layoutCases[activeIndex.intValue].first
            val spec = KhizrThemeCatalog.resolveSpec(currentCustom)
            KhizrTheme(themeSpec = spec) {
                DashboardScreen(
                    uiState = KhizrUiState(
                        preferences = KhizrUserPreferences(userName = "Sara", themeCustomization = currentCustom),
                        entitlementState = KhizrEntitlementState(tier = "PREMIUM", premiumThemesUnlocked = true)
                    ),
                    onOpenDrawer = {},
                    onOpenNotificationsOrIntegrations = {},
                    onCentralMicClick = {},
                    onHeyKhizrClick = {},
                    onSelectLanguage = {},
                    onNavigate = {},
                    onOpenQuickTool = {}
                )
            }
        }

        layoutCases.forEachIndexed { idx, (_, expectedText) ->
            activeIndex.intValue = idx
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText(expectedText).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun `ChatScreen renders all 4 bubble geometries cleanly across themes`() {
        val sampleMessages = listOf(
            ChatMessageEntity(id = 1L, sessionId = 1L, role = ChatMessageEntity.ROLE_USER, content = "Open settings in Roman Urdu"),
            ChatMessageEntity(id = 2L, sessionId = 1L, role = ChatMessageEntity.ROLE_MODEL, content = "Ji bilkul, main settings khol raha hoon.")
        )

        val bubbleIndex = androidx.compose.runtime.mutableIntStateOf(0)
        val styles = ChatBubbleStyle.entries

        composeTestRule.setContent {
            val bubbleStyle = styles[bubbleIndex.intValue]
            val custom = KhizrThemeCustomization(
                themeId = KhizrThemeId.ROYAL_GOLD,
                bubbleStyleOverride = bubbleStyle,
                preferLightSurface = bubbleStyle == ChatBubbleStyle.MINIMAL_LINE
            )
            val spec = KhizrThemeCatalog.resolveSpec(custom)
            KhizrTheme(themeSpec = spec) {
                ChatScreen(
                    uiState = KhizrUiState(
                        messages = sampleMessages,
                        preferences = KhizrUserPreferences(themeCustomization = custom),
                        entitlementState = KhizrEntitlementState(tier = "PREMIUM", premiumThemesUnlocked = true)
                    ),
                    onSendMessage = {},
                    onMicClick = {},
                    onSelectLanguage = {},
                    onNewSession = {},
                    onSpeakMessage = {},
                    onStopSpeaking = {},
                    onGenerateImageInChat = {},
                    onPickPhotoUri = {},
                    onEditPhotoInChat = {},
                    onOpenVoiceAssistant = {},
                    onBack = {}
                )
            }
        }

        styles.indices.forEach { idx ->
            bubbleIndex.intValue = idx
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Open settings in Roman Urdu").assertIsDisplayed()
            composeTestRule.onNodeWithText("Ji bilkul, main settings khol raha hoon.").assertIsDisplayed()
        }
    }

    @Test
    fun `KhizrVoiceCore renders all 9 distinct core styles cleanly with reducedMotion`() {
        val coreIndex = androidx.compose.runtime.mutableIntStateOf(0)
        val styles = CoreGeometryStyle.entries

        composeTestRule.setContent {
            val idx = coreIndex.intValue
            val style = styles[idx]
            val themeId = KhizrThemeId.entries[idx]
            val custom = KhizrThemeCustomization(themeId = themeId, reducedMotion = true)
            val spec = KhizrThemeCatalog.resolveSpec(custom)
            KhizrTheme(themeSpec = spec) {
                KhizrVoiceCore(
                    status = AssistantStatus.STANDBY,
                    rmsLevel = 0.35f,
                    onMicClick = {},
                    overrideCoreStyle = style
                )
            }
        }

        styles.indices.forEach { idx ->
            coreIndex.intValue = idx
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("central_mic_button").assertIsDisplayed()
        }
    }

    @Test
    fun `BuilderStudioScreen exposes themed file export action when generated code exists`() {
        val custom = KhizrThemeCustomization(themeId = KhizrThemeId.HOLOGRAPHIC, reducedMotion = true)
        val spec = KhizrThemeCatalog.resolveSpec(custom)

        composeTestRule.setContent {
            KhizrTheme(themeSpec = spec) {
                BuilderStudioScreen(
                    uiState = KhizrUiState(
                        builderState = BuilderStudioState(
                            targetType = BuilderTargetType.WEBSITE,
                            prompt = "Portfolio website",
                            generatedTitle = "Cheema Studio",
                            generatedCode = "<!DOCTYPE html><html><body><h1>Cheema Studio</h1></body></html>",
                            isGenerating = false
                        )
                    ),
                    onSelectTarget = {},
                    onPromptChange = {},
                    onGenerate = { _, _ -> },
                    onStopGenerating = {},
                    onClearProject = {},
                    onSaveToNotes = {},
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("builder_tab_code").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("builder_export_file_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("builder_copy_button").performScrollTo().assertIsDisplayed()
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val l1 = foreground.luminance().toDouble()
        val l2 = background.luminance().toDouble()
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }
}
