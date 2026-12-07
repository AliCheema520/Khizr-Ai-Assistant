package com.example.smart

import com.example.model.LanguageMode
import java.util.Locale

sealed interface AppMatchResolution {
    data class ExactMatch(val app: InstalledAppInfo) : AppMatchResolution
    data class Ambiguous(
        val query: String,
        val candidates: List<InstalledAppInfo>
    ) : AppMatchResolution

    data class NotFound(val query: String) : AppMatchResolution
}

data class ParsedAppCommand(
    val rawQuery: String,
    val normalizedQuery: String
)

/**
 * Pure-Kotlin natural-language command parser and app-name resolver for KHIZR Phase 1
 * (Mobile App Manager). Works offline with zero reflection or arbitrary code execution,
 * matching strictly against already-discovered [InstalledAppInfo] entries.
 */
object KhizrAppCommandEngine {

    private val GREETING_OR_NAME_PREFIX = Regex(
        "(?iu)^(?:hey\\s+|ok\\s+|okay\\s+|hello\\s+|hi\\s+|please\\s+|kindly\\s+|zara\\s+|bhai\\s+)?(?:khizr|khizar|khizer|خِضر|خضر)[,!.:\\s-]*"
    )

    private val POLITENESS_PREFIX = Regex(
        "(?iu)^(?:please\\s+|kindly\\s+|zara\\s+|can\\s+you\\s+|could\\s+you\\s+|would\\s+you\\s+|mera\\s+|meri\\s+|براہ\\s+کرم\\s+|مہربانی\\s+کر\\s+کے\\s+)+"
    )

    private val ENGLISH_LEADING_VERB = Regex(
        "(?iu)^(?:open|launch|start|run|kholo|khol\\s+do|khol\\s+dein|kholen|chalo|chalao|kholein)\\s+(?:the\\s+|my\\s+|app\\s+)?(.+?)(?:\\s+app(?:lication)?)?$"
    )

    private val TRAILING_VERB_EN_OR_ROMAN = Regex(
        "(?iu)^(.+?)\\s+(?:app\\s+)?(?:ko\\s+)?(?:open|launch|start|run)\\s*(?:karo|karen|karein|kr\\s*do|kar\\s*do|kar\\s*dein|krna|please)?$"
    )

    private val TRAILING_VERB_URDU_ROMAN = Regex(
        "(?iu)^(.+?)\\s+(?:app\\s+)?(?:ko\\s+)?(?:kholo|khol\\s+do|khol\\s+dein|kholen|kholein|chalao|chala\\s+do|chala\\s+dein)$"
    )

    private val URDU_SCRIPT_TRAILING_VERB = Regex(
        "^(.+?)\\s+(?:ایپ\\s+)?(?:کو\\s+)?(?:کھولو|کھولیں|کھول\\s+دو|کھول\\s+دیں|اوپن\\s+کرو|اوپن\\s+کریں|لانچ\\s+کرو|لانچ\\s+کریں|چلاؤ|چلائیں)$"
    )

    private val URDU_SCRIPT_LEADING_VERB = Regex(
        "^(?:کھولو|کھولیں|اوپن\\s+کرو|لانچ\\s+کرو|چلاؤ)\\s+(.+)$"
    )

    private val MULTI_STEP_CONNECTOR = Regex(
        "(?iu)\\b(?:aur|and|then|phir|us\\s+ke\\s+baad|اور|پھر)\\b"
    )

    private val APP_KEYWORD_ALIASES: Map<String, List<String>> = mapOf(
        "یوٹیوب" to listOf("youtube"),
        "واٹس ایپ" to listOf("whatsapp"),
        "وٹس ایپ" to listOf("whatsapp"),
        "واٹسایپ" to listOf("whatsapp"),
        "سیٹنگز" to listOf("settings"),
        "سیٹنگ" to listOf("settings"),
        "ترتیبات" to listOf("settings"),
        "کیمرہ" to listOf("camera"),
        "کیمرا" to listOf("camera"),
        "کروم" to listOf("chrome"),
        "گوگل" to listOf("google"),
        "جی میل" to listOf("gmail"),
        "فون" to listOf("phone", "dialer"),
        "ڈائلر" to listOf("phone", "dialer"),
        "پیغامات" to listOf("messages"),
        "میسجز" to listOf("messages"),
        "کیلکولیٹر" to listOf("calculator"),
        "کلاک" to listOf("clock"),
        "گھڑی" to listOf("clock"),
        "کیلنڈر" to listOf("calendar"),
        "گیلری" to listOf("gallery", "photos"),
        "فوٹوز" to listOf("photos", "gallery"),
        "پلے اسٹور" to listOf("play store", "google play"),
        "میپس" to listOf("maps"),
        "نقشہ" to listOf("maps"),
        "فائلز" to listOf("files"),
        "نوٹس" to listOf("notes", "keep"),
        "میوزک" to listOf("music", "yt music"),
        "فیس بک" to listOf("facebook"),
        "انسٹاگرام" to listOf("instagram"),
        "ٹک ٹاک" to listOf("tiktok"),
        "ٹیلی گرام" to listOf("telegram"),
        "اسپاٹیفائی" to listOf("spotify")
    )

    private val ENGLISH_SYNONYM_MAP: Map<String, List<String>> = mapOf(
        "setting" to listOf("settings"),
        "yt" to listOf("youtube"),
        "wa" to listOf("whatsapp"),
        "insta" to listOf("instagram"),
        "fb" to listOf("facebook"),
        "calc" to listOf("calculator"),
        "dialer" to listOf("phone"),
        "browser" to listOf("chrome", "browser"),
        "photo" to listOf("photos", "gallery"),
        "pictures" to listOf("photos", "gallery")
    )

    /**
     * Parses a single-step app open/launch command in English, Roman Urdu, or Urdu script.
     * Returns null for general AI questions or complex multi-step instructions containing
     * secondary clauses (which belong to conversation or future multi-step automation).
     */
    fun parseAppOpenCommand(rawInput: String): ParsedAppCommand? {
        val cleaned = rawInput
            .trim()
            .trimEnd('.', '!', '?', '۔')
            .replace(GREETING_OR_NAME_PREFIX, "")
            .replace(POLITENESS_PREFIX, "")
            .trim()

        if (cleaned.isEmpty() || MULTI_STEP_CONNECTOR.containsMatchIn(cleaned)) {
            return null
        }

        val extracted = when {
            URDU_SCRIPT_TRAILING_VERB.matches(cleaned) ->
                URDU_SCRIPT_TRAILING_VERB.find(cleaned)?.groupValues?.getOrNull(1)
            URDU_SCRIPT_LEADING_VERB.matches(cleaned) ->
                URDU_SCRIPT_LEADING_VERB.find(cleaned)?.groupValues?.getOrNull(1)
            ENGLISH_LEADING_VERB.matches(cleaned) ->
                ENGLISH_LEADING_VERB.find(cleaned)?.groupValues?.getOrNull(1)
            TRAILING_VERB_EN_OR_ROMAN.matches(cleaned) ->
                TRAILING_VERB_EN_OR_ROMAN.find(cleaned)?.groupValues?.getOrNull(1)
            TRAILING_VERB_URDU_ROMAN.matches(cleaned) ->
                TRAILING_VERB_URDU_ROMAN.find(cleaned)?.groupValues?.getOrNull(1)
            else -> null
        }?.trim()
            ?.removeSuffix(" app")
            ?.removeSuffix(" application")
            ?.trim()
            .orEmpty()

        if (extracted.isEmpty() || extracted.length > 60) return null
        return ParsedAppCommand(
            rawQuery = extracted,
            normalizedQuery = normalizeQuery(extracted)
        )
    }

    private val INDIRECT_APP_OPEN_CUE = Regex(
        "(?iu)(?:\\b(?:open|launch|start|kholo|khol|kholen|kholein|chalao|chala|open\\s+karo)\\b|کھولو|کھولیں|اوپن|لانچ|چلاؤ)"
    )

    fun hasIndirectAppOpenCue(rawInput: String): Boolean {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty() || MULTI_STEP_CONNECTOR.containsMatchIn(cleaned)) return false
        return INDIRECT_APP_OPEN_CUE.containsMatchIn(cleaned)
    }

    /**
     * Parses a follow-up clarification answer when KHIZR previously offered [candidates].
     * Supports ordinal selection ("1", "first", "pehli") as well as typing/saying the app name.
     */
    fun parseClarificationSelection(
        rawReply: String,
        candidates: List<InstalledAppInfo>
    ): InstalledAppInfo? {
        if (candidates.isEmpty()) return null
        val trimmed = rawReply.trim().trimEnd('.', '!', '?', '۔')
        val lower = trimmed.lowercase(Locale.ROOT)

        // Check numeric or ordinal answers
        val numericIndex = when (lower) {
            "1", "one", "first", "1st", "pehla", "pehli", "aik", "ek", "پہلا", "پہلی" -> 0
            "2", "two", "second", "2nd", "doosra", "dosra", "doosri", "dosri", "دوسرا", "دوسری" -> 1
            "3", "three", "third", "3rd", "teesra", "teesri", "تیسرا", "تیسری" -> 2
            "4", "four", "fourth", "4th", "chautha", "چوتھا" -> 3
            else -> lower.toIntOrNull()?.minus(1)
        }
        if (numericIndex != null && numericIndex in candidates.indices) {
            return candidates[numericIndex]
        }

        // First check direct match against candidate labels (handles app names like "Open Camera")
        val directMatch = resolveAppMatch(trimmed, candidates) as? AppMatchResolution.ExactMatch
        if (directMatch != null) return directMatch.app

        // Otherwise strip app-launch verbs (e.g. "HD Camera kholo") and match against candidates
        val extracted = parseAppOpenCommand(trimmed)?.rawQuery ?: trimmed
        val resolved = resolveAppMatch(extracted, candidates)
        return (resolved as? AppMatchResolution.ExactMatch)?.app
    }

    /**
     * Resolves [query] against [installedApps] using exact match, alias mapping,
     * whole-word match, prefix/contains match, and ambiguity detection.
     */
    fun resolveAppMatch(
        query: String,
        installedApps: List<InstalledAppInfo>
    ): AppMatchResolution {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty() || installedApps.isEmpty()) {
            return AppMatchResolution.NotFound(cleanQuery)
        }

        val searchTerms = expandSearchTerms(cleanQuery)

        // 1. Exact label match (case-insensitive)
        val exactLabelMatches = installedApps.filter { app ->
            val appLower = normalizeLabel(app.label)
            searchTerms.any { term -> appLower == term }
        }
        if (exactLabelMatches.size == 1) {
            return AppMatchResolution.ExactMatch(exactLabelMatches.first())
        }
        if (exactLabelMatches.size > 1) {
            return AppMatchResolution.Ambiguous(cleanQuery, exactLabelMatches.take(5))
        }

        // 2. Whole-word match inside app labels (e.g., "Camera" matching "Open Camera", "HD Camera")
        val scoredMatches = installedApps.mapNotNull { app ->
            val score = scoreAppCandidate(app, searchTerms)
            if (score > 0) app to score else null
        }.sortedWith(
            compareByDescending<Pair<InstalledAppInfo, Int>> { it.second }
                .thenBy { it.first.label.length }
                .thenBy { it.first.label.lowercase(Locale.ROOT) }
        )

        if (scoredMatches.isEmpty()) {
            return AppMatchResolution.NotFound(cleanQuery)
        }

        val topScore = scoredMatches.first().second
        val topTier = scoredMatches.filter { (_, score) -> score >= topScore - 5 }.map { it.first }

        return if (topTier.size == 1) {
            AppMatchResolution.ExactMatch(topTier.first())
        } else {
            AppMatchResolution.Ambiguous(cleanQuery, topTier.take(5))
        }
    }

    fun formatClarificationPrompt(
        resolution: AppMatchResolution.Ambiguous,
        languageMode: LanguageMode
    ): String {
        val numbered = resolution.candidates.mapIndexed { idx, app ->
            "${idx + 1}. ${app.label}"
        }.joinToString("\n")

        return when (languageMode) {
            LanguageMode.URDU ->
                "مجھے \"${resolution.query}\" سے ملتی جلتی ایک سے زیادہ ایپس ملی ہیں:\n$numbered\n\nبراہِ کرم بتائیں کہ میں کون سی ایپ کھولوں؟"
            LanguageMode.ROMAN_URDU ->
                "Mujhe \"${resolution.query}\" se milti julti aik se zyada apps mili hain:\n$numbered\n\nBataiye main in mein se kaun si app kholun?"
            LanguageMode.ENGLISH, LanguageMode.AUTO ->
                "I found multiple apps matching \"${resolution.query}\":\n$numbered\n\nWhich one would you like me to open?"
        }
    }

    fun formatLaunchConfirmation(
        app: InstalledAppInfo,
        languageMode: LanguageMode,
        userText: String
    ): String {
        val inferredMode = inferReplyMode(languageMode, userText)
        return when (inferredMode) {
            LanguageMode.URDU -> "${app.label} کھولی جا رہی ہے۔"
            LanguageMode.ROMAN_URDU -> "${app.label} khol raha hoon."
            LanguageMode.ENGLISH, LanguageMode.AUTO -> "Opening ${app.label}."
        }
    }

    fun formatNotFoundMessage(
        query: String,
        languageMode: LanguageMode,
        userText: String
    ): String {
        val inferredMode = inferReplyMode(languageMode, userText)
        return when (inferredMode) {
            LanguageMode.URDU ->
                "مجھے اس فون پر \"$query\" کے نام سے کوئی لانچ ہونے والی ایپ نہیں ملی۔ آپ Mobile Control میں جا کر انسٹال شدہ ایپس کی فہرست دیکھ سکتے ہیں۔"
            LanguageMode.ROMAN_URDU ->
                "Mujhe is phone par \"$query\" ke naam se koi launchable app nahi mili. Aap Smart Actions mein Mobile App Manager dekh sakte hain."
            LanguageMode.ENGLISH, LanguageMode.AUTO ->
                "I could not find an installed launchable app matching \"$query\" on this device. You can browse all visible apps in Mobile App Manager."
        }
    }

    private fun inferReplyMode(languageMode: LanguageMode, userText: String): LanguageMode {
        if (languageMode != LanguageMode.AUTO) return languageMode
        if (userText.any { ch -> ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' }) {
            return LanguageMode.URDU
        }
        val lower = userText.lowercase(Locale.ROOT)
        val romanMarkers = listOf("kholo", "karo", "karen", "karein", "chalao", "khol", "pehli", "doosri")
        return if (romanMarkers.any { it in lower }) LanguageMode.ROMAN_URDU else LanguageMode.ENGLISH
    }

    private fun normalizeQuery(raw: String): String {
        return raw.trim().lowercase(Locale.ROOT)
    }

    private fun normalizeLabel(raw: String): String {
        return raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[®™]"), "")
            .replace(Regex("\\s+"), " ")
    }

    private fun expandSearchTerms(query: String): List<String> {
        val terms = linkedSetOf<String>()
        val trimmedLower = query.trim().lowercase(Locale.ROOT)
        terms.add(trimmedLower)

        APP_KEYWORD_ALIASES[query.trim()]?.forEach { terms.add(it) }
        APP_KEYWORD_ALIASES[trimmedLower]?.forEach { terms.add(it) }
        ENGLISH_SYNONYM_MAP[trimmedLower]?.forEach { terms.add(it) }

        return terms.toList()
    }

    private fun scoreAppCandidate(app: InstalledAppInfo, searchTerms: List<String>): Int {
        val label = normalizeLabel(app.label)
        val labelTokens = label.split(Regex("[\\s._-]+")).filter { it.isNotBlank() }
        val pkgLast = app.packageName.substringAfterLast('.').lowercase(Locale.ROOT)

        var bestScore = 0
        for (term in searchTerms) {
            val score = when {
                label == term -> 100
                label.startsWith("$term ") -> 80
                labelTokens.any { it == term } -> 75
                label.startsWith(term) -> 65
                label.contains(term) && term.length >= 3 -> 55
                pkgLast == term && term.length >= 3 -> 45
                else -> 0
            }
            if (score > bestScore) bestScore = score
        }
        return bestScore
    }

    // -------------------------------------------------------------------------
    // Phase 2–5: Accessibility, Notifications, Device Controls & Multi-Step Plans
    // -------------------------------------------------------------------------

    private val SENSITIVE_CLICK_KEYWORDS = listOf(
        "send", "pay", "delete", "remove", "confirm", "submit", "buy", "transfer",
        "bhejo", "bhej", "payment", "حذف", "بھیجیں"
    )

    private val CLAUSE_SPLIT_REGEX = Regex(
        "(?iu)\\s+(?:aur|and|then|phir|us\\s+ke\\s+baad|اور|پھر)\\s+|\\s*,\\s*(?:then|phir|aur)\\s+"
    )

    private val SEARCH_CLAUSE_LEADING = Regex(
        "(?iu)^(?:search\\s+(?:for\\s+)?|find\\s+|talash\\s+karo\\s+|search\\s+karo\\s+)(.+)$"
    )
    private val SEARCH_CLAUSE_TRAILING = Regex(
        "(?iu)^(.+?)\\s+(?:ko\\s+)?(?:search|talash|find|dhundo)\\s*(?:karo|karen|karein|krna|kr\\s*do)?$"
    )
    private val SEARCH_CLAUSE_URDU = Regex(
        "^(.+?)\\s+(?:سرچ\\s+کرو|تلاش\\s+کرو|ڈھونڈو)$"
    )

    private val CLICK_CLAUSE_LEADING = Regex(
        "(?iu)^(?:click|tap|press|select|dabao|chuno)\\s+(?:on\\s+)?(?:the\\s+)?(.+?)(?:\\s+button)?$"
    )
    private val CLICK_CLAUSE_TRAILING = Regex(
        "(?iu)^(.+?)\\s+(?:par|pe|ko)?\\s*(?:click|tap|press|select|dabao)\\s*(?:karo|karen|karein|kr\\s*do)?$"
    )

    fun isRestrictedPersonalAccessAction(type: AutomationActionType): Boolean {
        return when (type) {
            AutomationActionType.SEARCH_IN_APP,
            AutomationActionType.SCROLL_DOWN,
            AutomationActionType.SCROLL_UP,
            AutomationActionType.CLICK_TARGET,
            AutomationActionType.NAVIGATE_BACK,
            AutomationActionType.NAVIGATE_HOME,
            AutomationActionType.NAVIGATE_RECENTS,
            AutomationActionType.READ_SCREEN,
            AutomationActionType.READ_NOTIFICATIONS -> true
            AutomationActionType.OPEN_APP,
            AutomationActionType.SET_VOLUME,
            AutomationActionType.SET_BRIGHTNESS,
            AutomationActionType.SET_DND,
            AutomationActionType.SET_TORCH,
            AutomationActionType.OPEN_WIFI_PANEL,
            AutomationActionType.OPEN_BLUETOOTH_SETTINGS -> false
        }
    }

    fun parseAutomationPlan(
        rawInput: String,
        allowPersonalDeviceAccess: Boolean = true
    ): List<AutomationStep>? {
        val cleaned = rawInput
            .trim()
            .trimEnd('.', '!', '?', '۔')
            .replace(GREETING_OR_NAME_PREFIX, "")
            .replace(POLITENESS_PREFIX, "")
            .trim()
        if (cleaned.isEmpty()) return null

        // Single-step assistant actions (excluding pure app-open, which stays in Phase 1 fast path)
        if (!MULTI_STEP_CONNECTOR.containsMatchIn(cleaned)) {
            val single = parseSingleNonOpenStep(cleaned, id = 1) ?: return null
            if (!allowPersonalDeviceAccess && isRestrictedPersonalAccessAction(single.type)) {
                return null
            }
            return listOf(single)
        }

        val clauses = cleaned
            .split(CLAUSE_SPLIT_REGEX)
            .map { it.trim().replace(POLITENESS_PREFIX, "").trim() }
            .filter { it.isNotEmpty() }

        if (clauses.size < 2) return null

        val steps = mutableListOf<AutomationStep>()
        for ((idx, clause) in clauses.withIndex()) {
            val step = parseClauseAsAnyStep(clause, id = idx + 1) ?: return null
            if (!allowPersonalDeviceAccess && isRestrictedPersonalAccessAction(step.type)) {
                return null
            }
            steps.add(step)
        }
        return if (steps.size >= 2) steps else null
    }

    private fun parseClauseAsAnyStep(clause: String, id: Int): AutomationStep? {
        // 1. Check Phase 1 app open command on the isolated clause
        parseAppOpenCommand(clause)?.let { appCmd ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.OPEN_APP,
                description = "Open ${appCmd.rawQuery}",
                argument = appCmd.rawQuery
            )
        }
        // 2. Check Phase 2–4 action
        return parseSingleNonOpenStep(clause, id)
    }

    private fun parseSingleNonOpenStep(clause: String, id: Int): AutomationStep? {
        val lower = clause.lowercase(Locale.ROOT).trim()

        // Notification commands (Phase 3)
        if (
            (lower.contains("notification") || lower.contains("notifications") || clause.contains("نوٹیفیکیشن")) &&
            (lower.contains("read") || lower.contains("summarize") || lower.contains("summary") ||
                lower.contains("check") || lower.contains("parho") || lower.contains("suna") ||
                lower.contains("batao") || lower.contains("dikhao") || clause.contains("سنا") || clause.contains("پڑھ"))
        ) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.READ_NOTIFICATIONS,
                description = "Summarize notifications from allowed apps"
            )
        }

        // Screen reading (Phase 2 — explicit request only)
        if (
            (lower.contains("screen") || clause.contains("اسکرین")) &&
            (lower.contains("read") || lower.contains("what") || lower.contains("parh") ||
                lower.contains("suna") || lower.contains("summarize") || lower.contains("dekho") ||
                clause.contains("پڑھ") || clause.contains("سنا") || clause.contains("کیا ہے"))
        ) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.READ_SCREEN,
                description = "Read visible non-sensitive screen content"
            )
        }

        // Scrolling (Phase 2)
        if (lower.contains("scroll down") || lower.contains("neeche scroll") || lower.contains("niche scroll") || clause.contains("نیچے سکرول")) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.SCROLL_DOWN,
                description = "Scroll down on current screen"
            )
        }
        if (lower.contains("scroll up") || lower.contains("oopar scroll") || lower.contains("upar scroll") || clause.contains("اوپر سکرول")) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.SCROLL_UP,
                description = "Scroll up on current screen"
            )
        }

        // Global navigation (Phase 2)
        if (lower == "go back" || lower == "back jao" || lower == "piche jao" || clause == "واپس جاؤ") {
            return AutomationStep(
                id = id,
                type = AutomationActionType.NAVIGATE_BACK,
                description = "Navigate back"
            )
        }
        if (lower == "go home" || lower == "home screen" || lower == "home jao" || lower == "home screen par jao") {
            return AutomationStep(
                id = id,
                type = AutomationActionType.NAVIGATE_HOME,
                description = "Go to Home screen"
            )
        }
        if (lower == "recent apps" || lower == "recents" || lower == "recent apps kholo") {
            return AutomationStep(
                id = id,
                type = AutomationActionType.NAVIGATE_RECENTS,
                description = "Open recent apps"
            )
        }

        // Torch / Flashlight (Phase 4)
        if (lower.contains("flashlight") || lower.contains("torch") || clause.contains("ٹارچ") || clause.contains("فلیش")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("bujhao") || clause.contains("بند")
            val turnOn = lower.contains("on") || lower.contains("chala") || lower.contains("jalao") || clause.contains("آن") || clause.contains("چلا")
            if (turnOff || turnOn) {
                val enable = !turnOff
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SET_TORCH,
                    description = if (enable) "Turn ON flashlight" else "Turn OFF flashlight",
                    boolArg = enable
                )
            }
        }

        // Do Not Disturb (Phase 4)
        if (lower.contains("dnd") || lower.contains("do not disturb")) {
            val turnOff = lower.contains("off") || lower.contains("band") || lower.contains("disable")
            val turnOn = lower.contains("on") || lower.contains("enable") || lower.contains("lagao") || lower.contains("chala")
            if (turnOff || turnOn) {
                val enable = !turnOff
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SET_DND,
                    description = if (enable) "Enable Do Not Disturb" else "Disable Do Not Disturb",
                    boolArg = enable
                )
            }
        }

        // Wi-Fi / Bluetooth supported settings panels (Phase 4)
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.OPEN_WIFI_PANEL,
                description = "Open Android Wi-Fi panel"
            )
        }
        if (lower.contains("bluetooth")) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.OPEN_BLUETOOTH_SETTINGS,
                description = "Open Android Bluetooth settings"
            )
        }

        // Volume / Mute (Phase 4)
        if (lower.contains("volume") || lower == "mute" || lower == "mute phone" || lower.contains("awaz")) {
            val pctMatch = Regex("\\b(\\d{1,3})\\s*%?").find(lower)
            val pct = pctMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100)
            val targetPct = when {
                pct != null -> pct
                lower.contains("mute") || lower.contains("silent") || lower.contains("zero") -> 0
                lower.contains("full") || lower.contains("max") -> 100
                lower.contains("up") || lower.contains("barhao") || lower.contains("zyada") || lower.contains("tez") -> -15 // +15 relative sentinel? Use explicit numericArg:
                lower.contains("down") || lower.contains("kam") || lower.contains("halka") -> -16
                else -> null
            }
            if (targetPct != null) {
                val desc = when (targetPct) {
                    -15 -> "Increase media volume"
                    -16 -> "Decrease media volume"
                    else -> "Set media volume to $targetPct%"
                }
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SET_VOLUME,
                    description = desc,
                    numericArg = targetPct
                )
            }
        }

        // Brightness (Phase 4)
        if (lower.contains("brightness") || lower.contains("roshni")) {
            val pctMatch = Regex("\\b(\\d{1,3})\\s*%?").find(lower)
            val pct = pctMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(5, 100)
            val targetPct = when {
                pct != null -> pct
                lower.contains("full") || lower.contains("max") -> 100
                lower.contains("low") || lower.contains("kam") || lower.contains("min") -> 20
                lower.contains("medium") || lower.contains("half") -> 50
                else -> null
            }
            if (targetPct != null) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SET_BRIGHTNESS,
                    description = "Set screen brightness to $targetPct%",
                    numericArg = targetPct
                )
            }
        }

        // Search inside current/opened app (Phase 2/5)
        val searchTarget = when {
            SEARCH_CLAUSE_LEADING.matches(clause) ->
                SEARCH_CLAUSE_LEADING.find(clause)?.groupValues?.getOrNull(1)
            SEARCH_CLAUSE_TRAILING.matches(clause) ->
                SEARCH_CLAUSE_TRAILING.find(clause)?.groupValues?.getOrNull(1)
            SEARCH_CLAUSE_URDU.matches(clause) ->
                SEARCH_CLAUSE_URDU.find(clause)?.groupValues?.getOrNull(1)
            else -> null
        }?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        if (!searchTarget.isNullOrBlank() && searchTarget.length <= 80) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.SEARCH_IN_APP,
                description = "Search for \"$searchTarget\" in app",
                argument = searchTarget
            )
        }

        // Click / Tap target (Phase 2)
        val clickTarget = when {
            CLICK_CLAUSE_LEADING.matches(clause) ->
                CLICK_CLAUSE_LEADING.find(clause)?.groupValues?.getOrNull(1)
            CLICK_CLAUSE_TRAILING.matches(clause) ->
                CLICK_CLAUSE_TRAILING.find(clause)?.groupValues?.getOrNull(1)
            else -> null
        }?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        if (!clickTarget.isNullOrBlank() && clickTarget.length <= 60) {
            val isSensitive = SENSITIVE_CLICK_KEYWORDS.any { clickTarget.lowercase(Locale.ROOT).contains(it) }
            return AutomationStep(
                id = id,
                type = AutomationActionType.CLICK_TARGET,
                description = "Tap \"$clickTarget\"",
                argument = clickTarget,
                requiresConfirmation = isSensitive
            )
        }

        return null
    }

    private val INDIRECT_AUTOMATION_CUE = Regex(
        "(?iu)(?:\\b(?:scroll|click|tap|notification|notifications|brightness|volume|flashlight|torch|wifi|wi-fi|bluetooth|dnd|disturb|screen\\s+parho|read\\s+screen|search\\s+karo|aur)\\b|نوٹیفیکیشن|اسکرین|سکرول|ٹارچ)"
    )

    private val PUBLIC_DEVICE_CONTROL_CUE = Regex(
        "(?iu)(?:\\b(?:brightness|volume|flashlight|torch|wifi|wi-fi|bluetooth|dnd|disturb)\\b|ٹارچ)"
    )

    fun hasIndirectAutomationCue(
        rawInput: String,
        allowPersonalDeviceAccess: Boolean = true
    ): Boolean {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return false
        return if (allowPersonalDeviceAccess) {
            INDIRECT_AUTOMATION_CUE.containsMatchIn(cleaned)
        } else {
            PUBLIC_DEVICE_CONTROL_CUE.containsMatchIn(cleaned)
        }
    }
}
