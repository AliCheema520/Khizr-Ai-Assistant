package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.KhizrAiRepository
import com.example.data.local.KhizrDatabase
import com.example.data.local.KhizrHistoryRepository
import com.example.data.local.KhizrNotesRepository
import com.example.data.local.KhizrPreferencesRepository
import com.example.model.KhizrUserPreferences
import com.example.model.KhizrUserProfile
import com.example.model.KhizrVoiceCatalog
import com.example.model.KhizrVoiceOption
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceGender
import com.example.ui.KhizrUiState
import com.example.ui.screens.ProfileSetupEditScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.KhizrTheme
import com.example.voice.KhizrAlwaysActivePolicy
import com.example.voice.KhizrPronunciation
import com.example.voice.KhizrTtsEngine
import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhizrMultiUserProfileVoiceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `male and female voice catalog enforces genuine voice pairing and natural female pitch`() {
        assertTrue(KhizrVoiceCatalog.maleVoices.size >= 4)
        assertTrue(KhizrVoiceCatalog.femaleVoices.size >= 4)
        assertEquals("Algenib", KhizrVoiceCatalog.DEFAULT_VOICE_ID)

        // Genuine pairing check rejects cross-gender combinations
        assertTrue(KhizrVoiceCatalog.isValidPair("Algenib", VoiceGender.MALE))
        assertFalse(KhizrVoiceCatalog.isValidPair("Algenib", VoiceGender.FEMALE))
        assertTrue(KhizrVoiceCatalog.isValidPair("Aoede", VoiceGender.FEMALE))
        assertFalse(KhizrVoiceCatalog.isValidPair("Aoede", VoiceGender.MALE))

        // Female voices must never default to a pitch-shifted low male pitch
        KhizrVoiceCatalog.femaleVoices.forEach { voice ->
            assertEquals(VoiceGender.FEMALE, voice.gender)
            assertTrue(
                "Female voice ${voice.id} must use natural pitch >= 0.95f",
                voice.defaultFallbackPitch >= 0.95f
            )
        }
    }

    @Test
    fun `offline tts voice classifier strictly separates male and female voices without substring bug`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val tts = KhizrTtsEngine(context, scope)
        try {
            assertEquals(VoiceGender.FEMALE, tts.classifyVoiceGender("en-us-x-sfg#female_2-local"))
            assertEquals(VoiceGender.FEMALE, tts.classifyVoiceGender("ur-pk-x-urf-local"))
            assertEquals(VoiceGender.FEMALE, tts.classifyVoiceGender("en-gb-x-gba-local"))
            assertEquals(VoiceGender.MALE, tts.classifyVoiceGender("en-gb-x-gbb-local"))
            assertEquals(VoiceGender.MALE, tts.classifyVoiceGender("ur-pk-x-urm-local"))
            assertTrue(tts.isLikelyFemaleVoice("google-female-voice"))
            assertFalse("Substring 'female' must never match Male!", tts.isLikelyMaleVoice("google-female-voice"))
        } finally {
            tts.release()
            scope.cancel()
        }
    }

    @Test
    fun `pronunciation cues adapt to genuine female vs male voice across English, Roman Urdu, and Urdu`() {
        val femaleAoede = KhizrVoiceCatalog.findById("Aoede")!!
        val maleAlgenib = KhizrVoiceCatalog.findById("Algenib")!!

        val femaleEn = KhizrPronunciation.formatForGeminiTts(
            text = "Hello Sara, KHIZR is ready.",
            languageMode = LanguageMode.ENGLISH,
            voiceOption = femaleAoede
        )
        assertTrue(femaleEn.style.contains("female", ignoreCase = true))
        assertTrue(femaleEn.style.contains("خِضر"))

        val femaleUrdu = KhizrPronunciation.formatForGeminiTts(
            text = "السلام علیکم سارہ، میں خضر ہوں۔",
            languageMode = LanguageMode.URDU,
            voiceOption = femaleAoede
        )
        assertTrue(femaleUrdu.transcript.contains("خِضر"))
        assertTrue(femaleUrdu.style.contains("female", ignoreCase = true))

        val maleRoman = KhizrPronunciation.formatForGeminiTts(
            text = "Assalam-o-Alaikum Bilal, main KHIZR hoon.",
            languageMode = LanguageMode.ROMAN_URDU,
            voiceOption = maleAlgenib
        )
        assertTrue(maleRoman.style.contains("deep male", ignoreCase = true))
        assertTrue(maleRoman.style.contains("Roman Urdu"))
    }

    @Test
    fun `multi-user profiles keep independent identities, greetings, and Firestore payloads`() {
        val saraProfile = KhizrUserProfile(
            userId = "uid_sara",
            email = "sara@example.com",
            fullName = "Sara Khan",
            preferredDisplayName = "Sara",
            profilePictureData = "data:image/jpeg;base64,/9j/4AAQ",
            preferredLanguage = LanguageMode.URDU.code,
            preferredVoiceId = "Aoede",
            preferredVoiceGender = VoiceGender.FEMALE.code,
            voicePitch = 1.0,
            profileCompleted = true
        )
        val bilalProfile = KhizrUserProfile(
            userId = "uid_bilal",
            email = "bilal@example.com",
            fullName = "Bilal Ahmed",
            preferredDisplayName = "Bilal",
            profilePictureData = null,
            preferredLanguage = LanguageMode.ENGLISH.code,
            preferredVoiceId = "Algenib",
            preferredVoiceGender = VoiceGender.MALE.code,
            voicePitch = 0.72,
            profileCompleted = true
        )

        val saraPrefs = saraProfile.toUserPreferences()
        val bilalPrefs = bilalProfile.toUserPreferences()

        assertEquals("Sara", saraPrefs.userName)
        assertEquals("Aoede", saraPrefs.preferredVoiceId)
        assertEquals(VoiceGender.FEMALE, saraPrefs.preferredVoiceGender)

        assertEquals("Bilal", bilalPrefs.userName)
        assertEquals("Algenib", bilalPrefs.preferredVoiceId)
        assertEquals(VoiceGender.MALE, bilalPrefs.preferredVoiceGender)

        val saraGreeting = KhizrAlwaysActivePolicy.buildPersonalizedVoiceGreeting(saraPrefs.userName)
        val bilalGreeting = KhizrAlwaysActivePolicy.buildPersonalizedVoiceGreeting(bilalPrefs.userName)
        assertTrue(saraGreeting.contains("Sara"))
        assertFalse(saraGreeting.contains("Bilal"))
        assertFalse(saraGreeting.contains("Ali Cheema"))
        assertTrue(bilalGreeting.contains("Bilal"))
        assertFalse(bilalGreeting.contains("Ali Cheema"))

        val aiRepo = KhizrAiRepository()
        val saraPrompt = aiRepo.buildSystemInstruction(LanguageMode.ENGLISH, ResponseStyle.GENERAL, "Sara")
        assertTrue(saraPrompt.contains("Sara"))
        assertFalse(saraPrompt.contains("Ali Cheema"))

        val deletePayload = saraProfile.toUpdatePayload(clearProfilePicture = true)
        assertTrue(deletePayload["profilePictureData"] === FieldValue.delete())
    }

    @Test
    fun `datastore and Room isolate data per authenticated UID and migrate v3 to v4 non-destructively`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = File(context.getDatabasePath("test_mig_v3_v4.db").path)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // Create a real v3 SQLite schema with pre-existing legacy rows
        val openHelper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.path)
                .callback(object : SupportSQLiteOpenHelper.Callback(3) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `conversation_sessions` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `title` TEXT NOT NULL,
                                `lastMessagePreview` TEXT NOT NULL,
                                `languageCode` TEXT NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL,
                                `messageCount` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `chat_messages` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `sessionId` INTEGER NOT NULL,
                                `role` TEXT NOT NULL,
                                `content` TEXT NOT NULL,
                                `timestamp` INTEGER NOT NULL,
                                `languageTag` TEXT NOT NULL,
                                `imagePath` TEXT DEFAULT NULL,
                                FOREIGN KEY(`sessionId`) REFERENCES `conversation_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS `index_chat_messages_sessionId` ON `chat_messages` (`sessionId`)")
                        db.execSQL(
                            """
                            CREATE TABLE IF NOT EXISTS `khizr_notes` (
                                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                `title` TEXT NOT NULL,
                                `content` TEXT NOT NULL,
                                `isTodo` INTEGER NOT NULL,
                                `isDone` INTEGER NOT NULL,
                                `createdAt` INTEGER NOT NULL,
                                `updatedAt` INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            "INSERT INTO conversation_sessions (`id`, `title`, `lastMessagePreview`, `languageCode`, `createdAt`, `updatedAt`, `messageCount`) VALUES (1, 'Legacy Session', 'Old message', 'ENGLISH', 100, 100, 1)"
                        )
                        db.execSQL("INSERT INTO khizr_notes VALUES (1, 'Legacy Note', 'Remember backup', 0, 0, 100, 100)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        openHelper.writableDatabase.close()
        openHelper.close()

        val roomDb = Room.databaseBuilder(context, KhizrDatabase::class.java, dbFile.path)
            .addMigrations(KhizrDatabase.MIGRATION_3_4)
            .allowMainThreadQueries()
            .build()

        try {
            val historyRepo = KhizrHistoryRepository(roomDb.khizrDao())
            val notesRepo = KhizrNotesRepository(roomDb.khizrDao())
            val prefsRepo = KhizrPreferencesRepository(context)

            // User A claims legacy data once
            assertTrue(prefsRepo.claimLegacyDataIfUnclaimed("user_a_uid"))
            historyRepo.claimLegacySessionsForUser("user_a_uid")
            notesRepo.claimLegacyNotesForUser("user_a_uid")

            // User B must NOT claim User A's legacy data
            assertFalse(prefsRepo.claimLegacyDataIfUnclaimed("user_b_uid"))

            // Create distinct sessions/notes per user
            historyRepo.createSession("Bilal question", LanguageMode.ENGLISH, ownerUid = "user_b_uid")
            notesRepo.addNote("Bilal Note", "Private to Bilal", isTodo = false, ownerUid = "user_b_uid")

            val userASessions = historyRepo.observeSessionsForUser("user_a_uid").first()
            val userBSessions = historyRepo.observeSessionsForUser("user_b_uid").first()
            assertEquals(1, userASessions.size)
            assertEquals("Legacy Session", userASessions.first().title)
            assertEquals(1, userBSessions.size)
            assertEquals("Bilal question", userBSessions.first().title)

            val userANotes = notesRepo.observeNotesForUser("user_a_uid").first()
            val userBNotes = notesRepo.observeNotesForUser("user_b_uid").first()
            assertEquals(1, userANotes.size)
            assertEquals("Legacy Note", userANotes.first().title)
            assertEquals(1, userBNotes.size)
            assertEquals("Bilal Note", userBNotes.first().title)

            // User switch in DataStore resets User A's identity & voice before User B loads
            prefsRepo.prepareUserSession("user_a_uid")
            prefsRepo.setUserName("Sara")
            prefsRepo.saveVoiceSelection(KhizrVoiceCatalog.findById("Aoede")!!)
            assertEquals("Sara", prefsRepo.preferencesFlow.first().userName)
            assertEquals("Aoede", prefsRepo.preferencesFlow.first().preferredVoiceId)

            prefsRepo.prepareUserSession("user_b_uid")
            val switched = prefsRepo.preferencesFlow.first()
            assertEquals("Friend", switched.userName)
            assertEquals("Algenib", switched.preferredVoiceId)
        } finally {
            roomDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun `ProfileSetupEditScreen submits personalized identity and selected female voice`() {
        var savedFullName: String? = null
        var savedDisplayName: String? = null
        var savedVoice: KhizrVoiceOption? = null

        composeTestRule.setContent {
            KhizrTheme {
                ProfileSetupEditScreen(
                    isFirstTimeSetup = true,
                    accountEmail = "amna@example.com",
                    suggestedFullName = "",
                    suggestedPhotoUrl = null,
                    uiState = KhizrUiState(),
                    onSaveProfile = { full, display, _, _, _, voice ->
                        savedFullName = full
                        savedDisplayName = display
                        savedVoice = voice
                    },
                    onPreviewVoice = { _, _, _ -> },
                    onStopVoice = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("profile_full_name_input").performScrollTo().performTextReplacement("Amna Tariq")
        composeTestRule.onNodeWithTag("profile_display_name_input").performScrollTo().performTextReplacement("Amna")
        composeTestRule.onNodeWithTag("profile_voice_gender_female").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("profile_voice_option_kore").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_profile_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Amna Tariq", savedFullName)
        assertEquals("Amna", savedDisplayName)
        assertNotNull(savedVoice)
        assertEquals("Kore", savedVoice?.id)
        assertEquals(VoiceGender.FEMALE, savedVoice?.gender)
    }

    @Test
    fun `SettingsScreen dual voice UI previews and saves female voice without silently changing selection`() {
        var previewedVoice: KhizrVoiceOption? = null
        var savedVoice: KhizrVoiceOption? = null

        composeTestRule.setContent {
            KhizrTheme {
                SettingsScreen(
                    uiState = KhizrUiState(
                        preferences = KhizrUserPreferences(
                            activeUserId = "uid_test",
                            userName = "Sara",
                            preferredVoiceId = "Algenib",
                            preferredVoiceGender = VoiceGender.MALE
                        )
                    ),
                    onSelectLanguage = {},
                    onSelectVoiceEngine = {},
                    onSelectResponseStyle = {},
                    onToggleAutoSpeak = {},
                    onVoicePitchChange = {},
                    onVoiceRateChange = {},
                    onTestVoice = {},
                    onStopVoice = {},
                    onBackToVoice = {},
                    onPreviewVoice = { previewedVoice = it },
                    onSaveVoicePreference = { savedVoice = it }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("voice_gender_female").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Aoede (Female)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("voice_option_aoede").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("preview_voice_aoede").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("save_voice_preference_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals("Aoede", previewedVoice?.id)
        assertEquals("Aoede", savedVoice?.id)
        assertEquals(VoiceGender.FEMALE, savedVoice?.gender)
    }
}
