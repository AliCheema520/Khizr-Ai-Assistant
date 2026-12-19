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

        if (cleaned.isEmpty() || MULTI_STEP_CONNECTOR.containsMatchIn(cleaned) || cleaned.contains(",")) {
            return null
        }

        // Never treat contact chats, message reading, screen Q&A, or weather queries as bare app-open commands
        if (parseContactWhatsAppClause(cleaned) != null ||
            parseReadLatestMessageClause(cleaned) != null ||
            parseUnderstandScreenClause(cleaned) != null ||
            com.example.weather.KhizrWeatherRepository.parseWeatherCommand(cleaned) != null
        ) {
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
        if (parseContactWhatsAppClause(cleaned) != null ||
            parseReadLatestMessageClause(cleaned) != null ||
            parseUnderstandScreenClause(cleaned) != null
        ) return false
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
    // Intent-Based Smart Automation & Device Controls (Option 3 — Play-Safe)
    // -------------------------------------------------------------------------

    private val CLAUSE_SPLIT_REGEX = Regex(
        "(?iu)\\s+(?:aur|and|then|phir|us\\s+ke\\s+baad|اور|پھر)\\s+|\\s*,\\s*"
    )

    private val CONTACT_WHATSAPP_CHAT_ROMAN = Regex(
        "(?iu)^(.+?)\\s+(?:ka|ki|ke)\\s+(?:whatsapp|wa)\\s+(?:chat|message|inbox)?\\s*(?:kholo|khol\\s+do|open\\s*(?:karo)?)$"
    )
    private val CONTACT_WHATSAPP_CHAT_EN = Regex(
        "(?iu)^(?:open|show|launch)\\s+(?:whatsapp\\s+(?:chat|conversation)\\s+(?:with|for|of)\\s+(.+?)|(.+?)(?:'s)?\\s+whatsapp\\s+chat)$"
    )
    private val CONTACT_WHATSAPP_GENERIC_CONTEXT = Regex(
        "(?iu)^(.+?)\\s+(?:ka|ki|ke)\\s+chat\\s*(?:kholo|open\\s*(?:karo)?)$"
    )

    private val READ_LATEST_MESSAGE_REGEX = Regex(
        "(?iu)(?:(?:(.+?)\\s+(?:ka|ki)\\s+)?(?:latest|last|newest|recent|naya|aakhri|pehla)\\s+(?:accessible\\s+|readable\\s+|visible\\s+)?(?:whatsapp\\s+|sms\\s+)?(?:message|msg|notification|پیغام)\\s*(?:parh\\s*kar\\s*sunao|parho|read\\s*karo|sunao|batao)?|(?:read|check)\\s+(?:my\\s+)?(?:latest|last|newest|recent)\\s+(?:accessible\\s+|readable\\s+|visible\\s+)?(?:message|notification|whatsapp|sms)(?:\\s+(?:from|by)\\s+(.+?))?)$"
    )

    private val REPLY_CONTACT_WITH_BODY = Regex(
        "(?iu)^(.+?)\\s+(?:ko|to)\\s+(?:whatsapp\\s+)?(?:reply|jawab)\\s*(?:likho|draft\\s+karo|bhejo|do|karo|send\\s+karo)?\\s*[:,-]\\s*(.+)$"
    )
    private val REPLY_CONTACT_NO_COLON = Regex(
        "(?iu)^(.+?)\\s+(?:ko|to)\\s+(?:whatsapp\\s+)?(?:reply|jawab)\\s+(?:likho|draft\\s+karo|bhejo|send\\s+karo)\\s+(.+)$"
    )
    private val REPLY_ENGLISH_WITH_BODY = Regex(
        "(?iu)^reply\\s+(?:to\\s+)?(.+?)\\s*[:,-]\\s*(.+)$"
    )
    private val REPLY_GENERIC_DRAFT = Regex(
        "(?iu)^(?:reply|jawab)\\s+(?:draft|likho|compose|tayyar|bhejo)\\s*(?:karo|karen|kr\\s*do)?\\s*(?:[:,-]?\\s*(.*))?$"
    )
    private val WHATSAPP_TO_CONTACT_WITH_BODY = Regex(
        "(?iu)^(.+?)\\s+ko\\s+whatsapp\\s+(?:par|pe|mein|me)?\\s*(?:message|msg)?\\s*(?:likho|bhejo|draft\\s+karo|send\\s+karo)?\\s*[:,-]?\\s*(.+)$"
    )

    private val CALL_CONTACT_ROMAN = Regex(
        "(?iu)^(.+?)\\s+(?:ko\\s+)?(?:call|phone)\\s+(?:karo|karen|karein|milao|laga\\s*do|lagao)$"
    )
    private val CALL_CONTACT_EN = Regex(
        "(?iu)^(?:call|dial|phone)\\s+([A-Za-z][A-Za-z\\s.'-]{1,40})$"
    )

    private val SCREEN_UNDERSTAND_REGEX = Regex(
        "(?iu)(?:meri\\s+screen\\s+(?:ko\\s+)?(?:samjho|dekh|read|batao)|screen\\s+(?:ko\\s+)?(?:samjho|share\\s+karo|read\\s+karo|explain\\s+karo)|understand\\s+my\\s+screen|(?:is|this|iss)\\s+screen\\s+(?:par|pe|on)\\s+(?:kya\\s+likha|what\\s+is|kya\\s+hai)|(?:is|this)\\s+error\\s+(?:ka\\s+solution|fix|explain)|yahan\\s+next\\s+kya\\s+karna\\s+hai|what\\s+(?:should\\s+i\\s+do\\s+next|is\\s+on\\s+my\\s+screen))"
    )

    private fun parseContactWhatsAppClause(clause: String, activeAppContext: String? = null): String? {
        CONTACT_WHATSAPP_CHAT_ROMAN.find(clause)?.groupValues?.getOrNull(1)?.trim()
            ?.takeIf { it.isNotBlank() }?.let { return it }
        CONTACT_WHATSAPP_CHAT_EN.find(clause)?.let { m ->
            val candidate = (m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: m.groupValues.getOrNull(2).orEmpty()).trim()
            if (candidate.isNotBlank()) return candidate
        }
        if (activeAppContext?.contains("whatsapp") == true || activeAppContext == "wa") {
            CONTACT_WHATSAPP_GENERIC_CONTEXT.find(clause)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() }?.let { return it }
        }
        return null
    }

    private fun parseReadLatestMessageClause(clause: String): String? {
        val m = READ_LATEST_MESSAGE_REGEX.find(clause.trim())
        if (m != null) {
            val fromRoman = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val fromEn = m.groupValues.getOrNull(2)?.trim().orEmpty()
            return fromRoman.ifBlank { fromEn }
        }
        val lower = clause.lowercase(Locale.ROOT)
        if ((lower.contains("latest message") || lower.contains("latest accessible message") ||
                lower.contains("aakhri message") || lower.contains("last message")) &&
            (lower.contains("parh") || lower.contains("read") || lower.contains("sunao") || lower.contains("batao"))
        ) {
            return ""
        }
        return null
    }

    private fun parseUnderstandScreenClause(clause: String): String? {
        val clean = clause.trim()
        return if (SCREEN_UNDERSTAND_REGEX.containsMatchIn(clean)) clean else null
    }

    private val SEARCH_CLAUSE_LEADING = Regex(
        "(?iu)^(?:search\\s+(?:for\\s+)?|find\\s+|talash\\s+karo\\s+|search\\s+karo\\s+)(.+)$"
    )
    private val SEARCH_CLAUSE_TRAILING = Regex(
        "(?iu)^(.+?)\\s+(?:ko\\s+)?(?:search|talash|find|dhundo)\\s*(?:karo|karen|karein|krna|kr\\s*do)?$"
    )
    private val SEARCH_CLAUSE_URDU = Regex(
        "^(.+?)\\s+(?:سرچ\\s+کرو|تلاش\\s+کرو|ڈھونڈو)$"
    )

    private val YOUTUBE_TARGET_PREFIX = Regex(
        "(?iu)^(?:on\\s+|in\\s+)?(?:youtube|yt|یوٹیوب)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|پر\\s+|میں\\s+)?(.+?)$"
    )
    private val YOUTUBE_TARGET_SUFFIX = Regex(
        "(?iu)^(.+?)\\s+(?:on|in)\\s+(?:youtube|yt)$"
    )
    private val MAPS_TARGET_PREFIX = Regex(
        "(?iu)^(?:on\\s+|in\\s+)?(?:google\\s+maps|maps|نقشہ|میپس)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|پر\\s+|میں\\s+)?(.+?)$"
    )
    private val MAPS_TARGET_SUFFIX = Regex(
        "(?iu)^(.+?)\\s+(?:on|in)\\s+(?:google\\s+maps|maps)$"
    )
    private val PLAY_STORE_TARGET_PREFIX = Regex(
        "(?iu)^(?:on\\s+|in\\s+)?(?:google\\s+play\\s+store|play\\s+store|playstore|پلے\\s+اسٹور)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|پر\\s+|میں\\s+)?(.+?)$"
    )
    private val PLAY_STORE_TARGET_SUFFIX = Regex(
        "(?iu)^(.+?)\\s+(?:on|in)\\s+(?:google\\s+play\\s+store|play\\s+store|playstore)$"
    )
    private val WEB_TARGET_PREFIX = Regex(
        "(?iu)^(?:on\\s+|in\\s+)?(?:google|chrome|web|browser|گوگل|کروم)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|پر\\s+|میں\\s+)?(.+?)$"
    )
    private val WEB_TARGET_SUFFIX = Regex(
        "(?iu)^(.+?)\\s+(?:on|in)\\s+(?:google|chrome|web|the\\s+web)$"
    )

    private val WHATSAPP_DRAFT_PREFIX = Regex(
        "(?iu)^(?:whatsapp|wa|واٹس\\s*ایپ)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|on\\s+)?(?:message\\s+|msg\\s+|text\\s+)?(.+?)(?:\\s+(?:message\\s+|msg\\s+)?(?:likho|bhejo|send\\s+karo|karo|draft\\s+karo))?$"
    )
    private val WHATSAPP_DRAFT_VERB = Regex(
        "(?iu)^(?:send\\s+|draft\\s+|compose\\s+)?(?:a\\s+)?whatsapp\\s+(?:message|msg|text)\\s+(.+)$"
    )

    private val MUSIC_TARGET_PREFIX = Regex(
        "(?iu)^(?:on\\s+|in\\s+)?(?:spotify|music|yt\\s+music|youtube\\s+music|اسپاٹیفائی|میوزک)\\s+(?:par\\s+|pe\\s+|mein\\s+|me\\s+|پر\\s+|میں\\s+)?(.+?)$"
    )
    private val MUSIC_TARGET_SUFFIX = Regex(
        "(?iu)^(.+?)\\s+(?:on|in)\\s+(?:spotify|music|yt\\s+music|youtube\\s+music)$"
    )
    private val MUSIC_PLAY_VERB = Regex(
        "(?iu)^(?:play|listen\\s+to)\\s+(.+?)\\s+(?:on\\s+)?(?:spotify|music)$"
    )

    private val EMAIL_DRAFT_LEADING = Regex(
        "(?iu)^(?:send\\s+|draft\\s+|compose\\s+|write\\s+)?(?:an?\\s+)?(?:e-?mail|gmail)\\s*(?:likho|bhejo|karo|draft\\s+karo)?\\s*[:,-]?\\s*(.+)$"
    )
    private val EMAIL_DRAFT_TRAILING = Regex(
        "(?iu)^(?:e-?mail|gmail)\\s+(?:par\\s+|pe\\s+|mein\\s+)?(.+?)\\s+(?:likho|bhejo|send\\s+karo|draft\\s+karo)$"
    )

    private val SMS_DRAFT_LEADING = Regex(
        "(?iu)^(?:send\\s+|draft\\s+|compose\\s+|write\\s+)?(?:an?\\s+)?(?:sms|text\\s+message)\\s*(?:likho|bhejo|karo|draft\\s+karo)?\\s*[:,-]?\\s*(.+)$"
    )
    private val SMS_DRAFT_PHONE_AND_BODY = Regex(
        "(?iu)^([+\\d][\\d\\s-]{2,18})\\s+(?:par\\s+|pe\\s+|ko\\s+|to\\s+)?(?:sms|text\\s+message)\\s+(?:likho|bhejo|karo|send\\s+karo|draft\\s+karo)?\\s*[:,-]?\\s*(.+)$"
    )

    private val DIAL_CLAUSE = Regex(
        "(?iu)^(?:(?:dial|call)\\s+([+\\d][\\d\\s-]{2,18})|([+\\d][\\d\\s-]{2,18})\\s+(?:dial|call)\\s*(?:karo|karen|karein|kr\\s*do)?)$"
    )

    private val SAVE_TODO_REGEX = Regex(
        "(?iu)^(?:add\\s+(?:to\\s+)?(?:my\\s+)?to-?do(?:\\s+list)?|to-?do\\s+(?:add|save|likho|likh)(?:\\s*(?:karo|karen|karein|kr\\s*do|dein))?|to-?do\\s+karo|remind\\s+me\\s+to|task\\s+(?:add|save)(?:\\s*(?:karo|karen|karein|kr\\s*do))?|ٹوڈو\\s+(?:شامل|محفوظ)\\s*(?:کرو|کریں)?)\\s*[:,-]?\\s*(.+)$"
    )
    private val SAVE_NOTE_REGEX = Regex(
        "(?iu)^(?:save\\s+(?:a\\s+|this\\s+)?note|take\\s+(?:a\\s+)?note|add\\s+(?:a\\s+)?note|note\\s+(?:save|likho|likh|banayein|banao)(?:\\s*(?:karo|karen|karein|kr\\s*do|dein))?|note\\s+karo|mera\\s+note\\s+likho|نوٹ\\s+(?:محفوظ|لکھو|بناؤ)\\s*(?:کرو|کریں)?)\\s*[:,-]?\\s*(.+)$"
    )

    private val CALENDAR_REMINDER_REGEX = Regex(
        "(?iu)^(?:add\\s+(?:a\\s+|an\\s+)?(?:calendar\\s+)?(?:event|reminder)|schedule\\s+(?:a\\s+)?(?:meeting|event|reminder)|calendar\\s+(?:par|pe|mein|me)\\s+|کیلنڈر\\s+(?:میں|پر)\\s+)(.+?)(?:\\s+(?:calendar\\s+(?:par|pe|mein|me)\\s+)?(?:add|save|set|shamil)\\s*(?:karo|karen|kr\\s*do)?)?$"
    )
    private val CALENDAR_TRAILING_REGEX = Regex(
        "(?iu)^(.+?)\\s+(?:ka\\s+reminder\\s+)?(?:calendar\\s+(?:par|pe|mein|me)|on\\s+calendar)\\s*(?:add|save|set)?\\s*(?:karo|karen|karein|kr\\s*do)?$"
    )

    fun parseAutomationPlan(rawInput: String): List<AutomationStep>? {
        val cleaned = rawInput
            .trim()
            .trimEnd('.', '!', '?', '۔')
            .replace(GREETING_OR_NAME_PREFIX, "")
            .replace(POLITENESS_PREFIX, "")
            .trim()
        if (cleaned.isEmpty()) return null

        val hasConjunction = MULTI_STEP_CONNECTOR.containsMatchIn(cleaned)
        val hasCommaBeforeColon = cleaned.indexOf(',').let { commaIdx ->
            val colonIdx = cleaned.indexOf(':')
            commaIdx >= 0 && (colonIdx < 0 || commaIdx < colonIdx)
        }

        // Single-step assistant actions (excluding pure app-open, which stays in Phase 1 fast path)
        if (!hasConjunction && !hasCommaBeforeColon) {
            val single = parseSingleNonOpenStep(cleaned, id = 1, activeAppContext = null) ?: return null
            return listOf(single)
        }

        val clauses = splitActionClauses(cleaned)

        if (clauses.size >= 2) {
            val rawSteps = mutableListOf<AutomationStep>()
            var lastAppContext: String? = null
            var lastContactContext: String? = null
            var allClausesMatched = true

            for ((idx, clause) in clauses.withIndex()) {
                val step = parseClauseAsAnyStep(
                    clause = clause,
                    id = idx + 1,
                    activeAppContext = lastAppContext,
                    activeContactContext = lastContactContext
                )
                if (step == null) {
                    allClausesMatched = false
                    break
                }
                // Collapse redundant [OPEN_APP(target), INTENT_FOR_SAME_TARGET] into one direct deep-link Intent
                // and skip immediately identical duplicate steps.
                val prev = rawSteps.lastOrNull()
                if (prev != null &&
                    prev.type == step.type &&
                    prev.argument.equals(step.argument, ignoreCase = true) &&
                    prev.boolArg == step.boolArg &&
                    prev.numericArg == step.numericArg
                ) {
                    // Duplicate step suppressed
                } else if (prev != null &&
                    prev.type == AutomationActionType.OPEN_APP &&
                    isSamePlatformSearchOrDraft(prev.argument, step.type)
                ) {
                    rawSteps[rawSteps.lastIndex] = step.copy(id = prev.id)
                } else {
                    rawSteps.add(step)
                }

                when (step.type) {
                    AutomationActionType.OPEN_APP -> {
                        lastAppContext = step.argument.lowercase(Locale.ROOT)
                    }
                    AutomationActionType.OPEN_CONTACT_WHATSAPP -> {
                        lastAppContext = "whatsapp"
                        lastContactContext = step.argument.substringBefore("|").trim().takeIf { it.isNotBlank() }
                    }
                    AutomationActionType.READ_LATEST_MESSAGE -> {
                        if (step.argument.isNotBlank()) {
                            lastContactContext = step.argument.trim()
                        }
                    }
                    AutomationActionType.CALL_CONTACT -> {
                        lastContactContext = step.argument.trim().takeIf { it.isNotBlank() }
                    }
                    else -> {
                        lastAppContext = null
                    }
                }
            }

            if (allClausesMatched && rawSteps.isNotEmpty()) {
                return rawSteps.mapIndexed { idx, step -> step.copy(id = idx + 1) }
            }
        }

        // Fallback when connector ('and' / 'aur' / ',') appears inside a single compound command,
        // e.g. "Battery aur storage check karo" or "Islamabad aur Lahore compare karo" or "Save note: milk, bread"
        val wholeSingle = parseSingleNonOpenStep(cleaned, id = 1, activeAppContext = null)
        if (wholeSingle != null && wholeSingle.type !in setOf(
                AutomationActionType.OPEN_WIFI_PANEL,
                AutomationActionType.OPEN_BLUETOOTH_SETTINGS,
                AutomationActionType.SEARCH_WEB
            )
        ) {
            return listOf(wholeSingle)
        }
        return null
    }

    private fun splitActionClauses(cleaned: String): List<String> {
        val colonIdx = cleaned.indexOf(':')
        val prefixToSplit = if (colonIdx > 0) cleaned.substring(0, colonIdx) else cleaned
        val trailingAfterColon = if (colonIdx > 0) cleaned.substring(colonIdx) else ""
        val parts = prefixToSplit
            .split(CLAUSE_SPLIT_REGEX)
            .map { it.trim().replace(POLITENESS_PREFIX, "").trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
        if (trailingAfterColon.isNotEmpty() && parts.isNotEmpty()) {
            parts[parts.lastIndex] = parts.last() + trailingAfterColon
        }
        return parts
    }

    private fun isSamePlatformSearchOrDraft(appArg: String, nextType: AutomationActionType): Boolean {
        val lower = appArg.lowercase(Locale.ROOT)
        return when (nextType) {
            AutomationActionType.OPEN_CONTACT_WHATSAPP -> lower.contains("whatsapp") || lower == "wa" || lower.contains("واٹس ایپ")
            AutomationActionType.SEARCH_YOUTUBE -> lower.contains("youtube") || lower == "yt" || lower.contains("یوٹیوب")
            AutomationActionType.SEARCH_MAPS -> lower.contains("map") || lower.contains("میپس") || lower.contains("نقشہ")
            AutomationActionType.SEARCH_PLAY_STORE -> lower.contains("play store") || lower.contains("playstore") || lower.contains("پلے اسٹور")
            AutomationActionType.SEARCH_MUSIC -> lower.contains("spotify") || lower.contains("music") || lower.contains("اسپاٹیفائی")
            AutomationActionType.SEARCH_WEB -> lower == "google" || lower.contains("chrome") || lower.contains("browser") || lower.contains("گوگل") || lower.contains("کروم")
            AutomationActionType.COMPOSE_WHATSAPP -> lower.contains("whatsapp") || lower == "wa" || lower.contains("واٹس ایپ")
            AutomationActionType.COMPOSE_EMAIL -> lower.contains("gmail") || lower.contains("mail") || lower.contains("جی میل")
            AutomationActionType.COMPOSE_SMS -> lower.contains("message") || lower.contains("sms") || lower.contains("میسجز")
            AutomationActionType.SET_ALARM, AutomationActionType.SET_TIMER -> lower.contains("clock") || lower.contains("کلاک") || lower.contains("گھڑی")
            AutomationActionType.ADD_CALENDAR_EVENT -> lower.contains("calendar") || lower.contains("کیلنڈر")
            else -> false
        }
    }

    private fun parseClauseAsAnyStep(
        clause: String,
        id: Int,
        activeAppContext: String?,
        activeContactContext: String? = null
    ): AutomationStep? {
        parseSingleNonOpenStep(clause, id, activeAppContext, activeContactContext)?.let { return it }
        parseAppOpenCommand(clause)?.let { appCmd ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.OPEN_APP,
                description = "Open ${appCmd.rawQuery}",
                argument = appCmd.rawQuery
            )
        }
        return null
    }

    private fun stripSearchVerbs(text: String): String {
        val trimmed = text.trim()
        val candidate = when {
            SEARCH_CLAUSE_LEADING.matches(trimmed) ->
                SEARCH_CLAUSE_LEADING.find(trimmed)?.groupValues?.getOrNull(1)
            SEARCH_CLAUSE_TRAILING.matches(trimmed) ->
                SEARCH_CLAUSE_TRAILING.find(trimmed)?.groupValues?.getOrNull(1)
            SEARCH_CLAUSE_URDU.matches(trimmed) ->
                SEARCH_CLAUSE_URDU.find(trimmed)?.groupValues?.getOrNull(1)
            else -> trimmed
        }?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        return candidate.orEmpty()
    }

    private fun extractScopedSearch(clause: String, prefixRegex: Regex, suffixRegex: Regex): String? {
        prefixRegex.find(clause)?.groupValues?.getOrNull(1)?.let { rest ->
            val cleaned = stripSearchVerbs(rest)
            if (cleaned.isNotBlank() && (
                    SEARCH_CLAUSE_LEADING.containsMatchIn(clause) ||
                        SEARCH_CLAUSE_TRAILING.containsMatchIn(clause) ||
                        SEARCH_CLAUSE_URDU.containsMatchIn(clause) ||
                        clause.lowercase(Locale.ROOT).contains("par") ||
                        clause.lowercase(Locale.ROOT).contains("mein") ||
                        clause.lowercase(Locale.ROOT).contains("pe") ||
                        clause.contains("پر") ||
                        clause.contains("میں")
                    )
            ) {
                return cleaned
            }
        }
        val baseWithoutVerb = stripSearchVerbs(clause)
        if (baseWithoutVerb != clause.trim()) {
            suffixRegex.find(baseWithoutVerb)?.groupValues?.getOrNull(1)?.let { q ->
                val cleaned = q.trim()
                if (cleaned.isNotBlank()) return cleaned
            }
        }
        return null
    }

    private fun parseAlarmStep(clause: String, id: Int): AutomationStep? {
        val lower = clause.lowercase(Locale.ROOT)
        if (!lower.contains("alarm") && !clause.contains("الارم")) return null
        if (lower.startsWith("what") || lower.startsWith("explain") || lower.startsWith("why")) return null

        val timeMatch = Regex("(?iu)\\b(\\d{1,2})(?:[:.](\\d{2}))?\\s*(a\\.?m\\.?|p\\.?m\\.?)?\\b").find(lower)
            ?: return null
        val rawHour = timeMatch.groupValues.getOrNull(1)?.toIntOrNull() ?: return null
        val minute = (timeMatch.groupValues.getOrNull(2)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val meridiem = timeMatch.groupValues.getOrNull(3)?.replace(".", "")?.lowercase(Locale.ROOT).orEmpty()

        var hour = rawHour.coerceIn(0, 23)
        when {
            meridiem == "pm" && hour in 1..11 -> hour += 12
            meridiem == "am" && hour == 12 -> hour = 0
            meridiem.isEmpty() -> {
                val isEveningCue = lower.contains("raat") || lower.contains("sham") || lower.contains("evening") ||
                    lower.contains("night") || clause.contains("رات") || clause.contains("شام")
                if (isEveningCue && hour in 1..11) hour += 12
                val isMorningCue = lower.contains("subah") || lower.contains("fajr") || lower.contains("morning") || clause.contains("صبح")
                if (isMorningCue && hour == 12) hour = 0
            }
        }

        val label = when {
            lower.contains("fajr") -> "Fajr"
            lower.contains("tahajjud") -> "Tahajjud"
            lower.contains("meeting") -> "Meeting"
            else -> "KHIZR Alarm"
        }
        val formattedTime = String.format(Locale.US, "%02d:%02d", hour, minute)
        return AutomationStep(
            id = id,
            type = AutomationActionType.SET_ALARM,
            description = "Set alarm for $formattedTime ($label)",
            argument = label,
            numericArg = hour * 100 + minute
        )
    }

    private fun parseTimerStep(clause: String, id: Int): AutomationStep? {
        val lower = clause.lowercase(Locale.ROOT)
        if (!lower.contains("timer") && !lower.contains("countdown") && !clause.contains("ٹائمر")) return null
        if (lower.startsWith("what") || lower.startsWith("explain")) return null

        val match = Regex("(?iu)\\b(\\d{1,4})\\s*(hr|hrs|hour|hours|ghanta|ghante|min|mins|minute|minutes|منٹ|sec|secs|second|seconds|سیکنڈ)?\\b")
            .find(lower) ?: return null
        val amount = match.groupValues.getOrNull(1)?.toIntOrNull()?.coerceAtLeast(1) ?: return null
        val unit = match.groupValues.getOrNull(2).orEmpty()

        val seconds = when {
            unit.startsWith("hr") || unit.startsWith("hour") || unit.startsWith("ghant") -> amount * 3600
            unit.startsWith("sec") || unit.contains("سیکنڈ") -> amount
            else -> amount * 60
        }.coerceIn(1, 86_400)

        return AutomationStep(
            id = id,
            type = AutomationActionType.SET_TIMER,
            description = "Start ${seconds / 60}m ${seconds % 60}s timer",
            argument = "KHIZR Timer",
            numericArg = seconds
        )
    }

    private fun parseSingleNonOpenStep(
        clause: String,
        id: Int,
        activeAppContext: String?,
        activeContactContext: String? = null
    ): AutomationStep? {
        val lower = clause.lowercase(Locale.ROOT).trim()

        // 00a. Live Screen Understanding (opt-in MediaProjection + Gemini visual Q&A)
        parseUnderstandScreenClause(clause)?.let { screenQ ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.UNDERSTAND_SCREEN,
                description = "Understand live screen (${screenQ.take(40)})",
                argument = screenQ
            )
        }

        // 00b. Weather Intelligence & City Comparison
        com.example.weather.KhizrWeatherRepository.parseWeatherCommand(clause)?.let { weatherQuery ->
            return when (weatherQuery) {
                is com.example.weather.WeatherIntentQuery.CompareCities -> AutomationStep(
                    id = id,
                    type = AutomationActionType.WEATHER_COMPARE,
                    description = "Compare live weather: ${weatherQuery.firstCity} vs ${weatherQuery.secondCity}",
                    argument = "${weatherQuery.firstCity}|${weatherQuery.secondCity}"
                )
                else -> AutomationStep(
                    id = id,
                    type = AutomationActionType.WEATHER_QUERY,
                    description = "Fetch live weather: ${clause.take(44)}",
                    argument = clause
                )
            }
        }

        // 00c. Contact WhatsApp Chat Navigation ("Ali ka WhatsApp chat kholo")
        parseContactWhatsAppClause(clause, activeAppContext)?.let { contactName ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.OPEN_CONTACT_WHATSAPP,
                description = "Open WhatsApp chat with $contactName",
                argument = contactName
            )
        }

        // 00d. Read Latest Notification Message ("Latest message parh kar sunao" / "latest accessible message parho")
        parseReadLatestMessageClause(clause)?.let { rawFilter ->
            val effectiveFilter = rawFilter.ifBlank { activeContactContext.orEmpty() }
            return AutomationStep(
                id = id,
                type = AutomationActionType.READ_LATEST_MESSAGE,
                description = if (effectiveFilter.isNotBlank()) "Read latest message from $effectiveFilter" else "Read latest notification message",
                argument = effectiveFilter
            )
        }

        // 00e. Reply Drafting to Contact or Active Message (always confirmed before execution)
        WHATSAPP_TO_CONTACT_WITH_BODY.find(clause)?.let { m ->
            val contact = m.groupValues[1].trim()
            val body = m.groupValues[2].trim().removeSurrounding("\"").removeSurrounding("'")
            if (contact.isNotBlank() && body.isNotBlank()) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.PREPARE_CONTACT_REPLY,
                    description = "Prepare WhatsApp reply to $contact: \"$body\"",
                    argument = "$contact|$body",
                    requiresConfirmation = true
                )
            }
        }
        REPLY_GENERIC_DRAFT.find(clause)?.let { m ->
            val body = m.groupValues.getOrNull(1)?.trim().orEmpty().removeSurrounding("\"").removeSurrounding("'")
            val recipient = activeContactContext.orEmpty()
            return AutomationStep(
                id = id,
                type = AutomationActionType.PREPARE_CONTACT_REPLY,
                description = buildString {
                    append("Prepare reply draft")
                    if (recipient.isNotBlank()) append(" to $recipient")
                    if (body.isNotBlank()) append(": \"$body\"")
                },
                argument = "$recipient|$body",
                requiresConfirmation = true
            )
        }
        (REPLY_CONTACT_WITH_BODY.find(clause) ?: REPLY_CONTACT_NO_COLON.find(clause) ?: REPLY_ENGLISH_WITH_BODY.find(clause))?.let { m ->
            val contact = m.groupValues[1].trim()
            val body = m.groupValues[2].trim().removeSurrounding("\"").removeSurrounding("'")
            if (contact.isNotBlank() && body.isNotBlank()) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.PREPARE_CONTACT_REPLY,
                    description = "Prepare reply to $contact: \"$body\"",
                    argument = "$contact|$body",
                    requiresConfirmation = true
                )
            }
        }

        // 0a. Local Room Note or To-Do (Play-safe on-device storage)
        SAVE_TODO_REGEX.find(clause)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { todoText ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.SAVE_TODO,
                description = "Add to To-Do list: \"$todoText\"",
                argument = todoText
            )
        }
        SAVE_NOTE_REGEX.find(clause)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { noteText ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.SAVE_NOTE,
                description = "Save note: \"$noteText\"",
                argument = noteText
            )
        }

        // 0b. Alarm & Countdown Timer (normal SET_ALARM permission)
        parseAlarmStep(clause, id)?.let { return it }
        parseTimerStep(clause, id)?.let { return it }

        // 0c. Calendar Event / Reminder Intent
        val calTitle = (CALENDAR_REMINDER_REGEX.find(clause)?.groupValues?.getOrNull(1)
            ?: CALENDAR_TRAILING_REGEX.find(clause)?.groupValues?.getOrNull(1))
            ?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        if (!calTitle.isNullOrBlank() && calTitle.length <= 100 &&
            (lower.contains("calendar") || lower.contains("reminder") || lower.contains("schedule") || clause.contains("کیلنڈر"))
        ) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.ADD_CALENDAR_EVENT,
                description = "Add Calendar reminder: \"$calTitle\"",
                argument = calTitle
            )
        }

        // 0d. Live Battery / Storage / Network Health Query
        val asksStatus = (lower.contains("battery") || lower.contains("storage") || lower.contains("space") ||
            lower.contains("phone status") || lower.contains("device status") || clause.contains("بیٹری") || clause.contains("اسٹوریج")) &&
            (lower.contains("check") || lower.contains("status") || lower.contains("kitn") || lower.contains("bata") ||
                lower.contains("how much") || lower.contains("what is") || lower.contains("show") ||
                clause.contains("کتنی") || clause.contains("بتا") || clause.contains("چیک")) &&
            !lower.contains("why") && !lower.contains("save battery") && !lower.contains("drain")
        if (asksStatus) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.CHECK_DEVICE_STATUS,
                description = "Check live battery, storage & network status"
            )
        }

        // 1. Torch / Flashlight (Hardware API)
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

        // 2. Do Not Disturb (Android Notification Policy API)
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

        // 3. Wi-Fi / Bluetooth supported settings panels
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

        // 4. Volume / Mute
        if (lower.contains("volume") || lower == "mute" || lower == "mute phone" || lower.contains("awaz")) {
            val pctMatch = Regex("\\b(\\d{1,3})\\s*%?").find(lower)
            val pct = pctMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 100)
            val targetPct = when {
                pct != null -> pct
                lower.contains("mute") || lower.contains("silent") || lower.contains("zero") -> 0
                lower.contains("full") || lower.contains("max") -> 100
                lower.contains("up") || lower.contains("barhao") || lower.contains("zyada") || lower.contains("tez") -> -15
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

        // 5. Brightness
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

        // 6. Dialer Draft & Contact Call (zero CALL_PHONE; opens pre-filled Android Dialer AFTER confirmation)
        DIAL_CLAUSE.find(clause)?.let { match ->
            val number = (match.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                ?: match.groupValues.getOrNull(2).orEmpty()).trim()
            if (number.count { it.isDigit() } >= 3) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.DIAL_NUMBER_DRAFT,
                    description = "Open Dialer for $number",
                    argument = number,
                    requiresConfirmation = true
                )
            }
        }
        if (clause.count { it.isDigit() } < 3 &&
            !lower.contains("video call") && !lower.contains("api call")
        ) {
            val contactToCall = (CALL_CONTACT_ROMAN.find(clause)?.groupValues?.getOrNull(1)
                ?: CALL_CONTACT_EN.find(clause)?.groupValues?.getOrNull(1))
                ?.trim()
                ?.takeIf {
                    it.isNotBlank() &&
                        it.lowercase(Locale.ROOT) !in setOf("kisi", "someone", "number", "phone", "karo")
                }
            if (contactToCall != null) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.CALL_CONTACT,
                    description = "Call $contactToCall via Android Dialer",
                    argument = contactToCall,
                    requiresConfirmation = true
                )
            }
        }

        // 6b. SMS Draft (zero SEND_SMS / READ_CONTACTS permission)
        SMS_DRAFT_PHONE_AND_BODY.find(clause)?.let { m ->
            val phone = m.groupValues[1].trim()
            val body = m.groupValues[2].trim().removeSurrounding("\"").removeSurrounding("'")
            if (phone.count { it.isDigit() } >= 3 && body.isNotBlank()) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.COMPOSE_SMS,
                    description = "Prepare SMS draft to $phone: \"$body\"",
                    argument = "$phone|$body",
                    requiresConfirmation = true
                )
            }
        }
        SMS_DRAFT_LEADING.find(clause)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { smsBody ->
            val cleanSms = smsBody.removeSurrounding("\"").removeSurrounding("'")
            return AutomationStep(
                id = id,
                type = AutomationActionType.COMPOSE_SMS,
                description = "Prepare SMS draft: \"$cleanSms\"",
                argument = cleanSms,
                requiresConfirmation = true
            )
        }

        // 6c. Email Draft (zero account/permission required; uses mailto: Intent)
        val emailBody = (EMAIL_DRAFT_LEADING.find(clause)?.groupValues?.getOrNull(1)
            ?: EMAIL_DRAFT_TRAILING.find(clause)?.groupValues?.getOrNull(1))
            ?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        if (!emailBody.isNullOrBlank() && emailBody.length <= 240 &&
            (lower.contains("email") || lower.contains("e-mail") || lower.contains("gmail"))
        ) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.COMPOSE_EMAIL,
                description = "Prepare Email draft: \"$emailBody\"",
                argument = emailBody,
                requiresConfirmation = true
            )
        }

        // 7. WhatsApp Message Draft (zero Accessibility; opens WhatsApp/Share sheet for user to tap Send)
        val waText = (WHATSAPP_DRAFT_VERB.find(clause)?.groupValues?.getOrNull(1)
            ?: WHATSAPP_DRAFT_PREFIX.find(clause)?.groupValues?.getOrNull(1))
            ?.trim()?.removeSurrounding("\"")?.removeSurrounding("'")
        if (!waText.isNullOrBlank() && waText.length <= 160 &&
            (lower.contains("message") || lower.contains("msg") || lower.contains("likho") ||
                lower.contains("bhejo") || lower.contains("send") || lower.contains("draft") || lower.contains("compose"))
        ) {
            return AutomationStep(
                id = id,
                type = AutomationActionType.COMPOSE_WHATSAPP,
                description = "Prepare WhatsApp draft: \"$waText\"",
                argument = waText,
                requiresConfirmation = true
            )
        }

        // 8. Scoped Intent Searches (YouTube, Maps, Play Store, Spotify/Music, Web/Google)
        extractScopedSearch(clause, YOUTUBE_TARGET_PREFIX, YOUTUBE_TARGET_SUFFIX)?.let { ytQuery ->
            if (ytQuery.length <= 80) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SEARCH_YOUTUBE,
                    description = "Search YouTube for \"$ytQuery\"",
                    argument = ytQuery
                )
            }
        }
        MUSIC_PLAY_VERB.find(clause)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() && it.length <= 80 }?.let { songQuery ->
            return AutomationStep(
                id = id,
                type = AutomationActionType.SEARCH_MUSIC,
                description = "Search music for \"$songQuery\"",
                argument = songQuery
            )
        }
        extractScopedSearch(clause, MUSIC_TARGET_PREFIX, MUSIC_TARGET_SUFFIX)?.let { musicQuery ->
            if (musicQuery.length <= 80) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SEARCH_MUSIC,
                    description = "Search Spotify / Music for \"$musicQuery\"",
                    argument = musicQuery
                )
            }
        }
        extractScopedSearch(clause, MAPS_TARGET_PREFIX, MAPS_TARGET_SUFFIX)?.let { mapQuery ->
            if (mapQuery.length <= 80) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SEARCH_MAPS,
                    description = "Search Maps for \"$mapQuery\"",
                    argument = mapQuery
                )
            }
        }
        extractScopedSearch(clause, PLAY_STORE_TARGET_PREFIX, PLAY_STORE_TARGET_SUFFIX)?.let { playQuery ->
            if (playQuery.length <= 80) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SEARCH_PLAY_STORE,
                    description = "Search Play Store for \"$playQuery\"",
                    argument = playQuery
                )
            }
        }
        extractScopedSearch(clause, WEB_TARGET_PREFIX, WEB_TARGET_SUFFIX)?.let { webQuery ->
            if (webQuery.length <= 80) {
                return AutomationStep(
                    id = id,
                    type = AutomationActionType.SEARCH_WEB,
                    description = "Search Web for \"$webQuery\"",
                    argument = webQuery
                )
            }
        }

        // 9. Context-aware or generic search intent (e.g. step 2 in "YouTube kholo aur Naat search karo")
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
            return when {
                activeAppContext?.contains("youtube") == true || activeAppContext == "yt" || activeAppContext?.contains("یوٹیوب") == true ->
                    AutomationStep(
                        id = id,
                        type = AutomationActionType.SEARCH_YOUTUBE,
                        description = "Search YouTube for \"$searchTarget\"",
                        argument = searchTarget
                    )
                activeAppContext?.contains("spotify") == true || activeAppContext?.contains("music") == true || activeAppContext?.contains("اسپاٹیفائی") == true ->
                    AutomationStep(
                        id = id,
                        type = AutomationActionType.SEARCH_MUSIC,
                        description = "Search Music for \"$searchTarget\"",
                        argument = searchTarget
                    )
                activeAppContext?.contains("map") == true || activeAppContext?.contains("میپس") == true || activeAppContext?.contains("نقشہ") == true ->
                    AutomationStep(
                        id = id,
                        type = AutomationActionType.SEARCH_MAPS,
                        description = "Search Maps for \"$searchTarget\"",
                        argument = searchTarget
                    )
                activeAppContext?.contains("play") == true || activeAppContext?.contains("پلے اسٹور") == true ->
                    AutomationStep(
                        id = id,
                        type = AutomationActionType.SEARCH_PLAY_STORE,
                        description = "Search Play Store for \"$searchTarget\"",
                        argument = searchTarget
                    )
                else ->
                    AutomationStep(
                        id = id,
                        type = AutomationActionType.SEARCH_WEB,
                        description = "Search Web for \"$searchTarget\"",
                        argument = searchTarget
                    )
            }
        }

        return null
    }

    private val INDIRECT_AUTOMATION_CUE = Regex(
        "(?iu)(?:\\b(?:youtube|maps|play\\s+store|spotify|whatsapp|email|e-?mail|sms|dial|call|reply|message|notification|screen|weather|mausam|alarm|timer|calendar|reminder|note|todo|to-do|battery|storage|brightness|volume|flashlight|torch|wifi|wi-fi|bluetooth|dnd|disturb|search\\s+karo|aur)\\b|یوٹیوب|میپس|پلے\\s+اسٹور|اسپاٹیفائی|الارم|ٹائمر|کیلنڈر|نوٹ|بیٹری|ٹارچ|موسم|بارش|سرچ\\s+کرو)"
    )

    fun hasIndirectAutomationCue(rawInput: String): Boolean {
        val cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return false
        return INDIRECT_AUTOMATION_CUE.containsMatchIn(cleaned)
    }
}
