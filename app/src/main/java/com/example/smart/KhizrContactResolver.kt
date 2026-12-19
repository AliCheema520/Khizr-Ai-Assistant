package com.example.smart

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.util.Locale

data class ResolvedContact(
    val id: String,
    val displayName: String,
    val phoneNumber: String,
    val phoneTypeLabel: String = "Mobile"
)

sealed interface ContactResolution {
    data class ExactMatch(val contact: ResolvedContact) : ContactResolution
    data class Ambiguous(
        val query: String,
        val candidates: List<ResolvedContact>
    ) : ContactResolution

    data class NotFound(val query: String) : ContactResolution
    data object PermissionMissing : ContactResolution
}

/**
 * Pure-Kotlin contact matching + permission-gated Android ContactsContract lookup.
 * Requires explicit user grant of READ_CONTACTS; never accesses contacts silently when denied.
 */
object KhizrContactResolver {

    fun hasContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun normalizePhoneDigits(rawPhone: String): String {
        return rawPhone.trim().filter { it.isDigit() || it == '+' }
    }

    /**
     * Normalizes local Pakistani mobile numbers (03xx...) or E.164 numbers into
     * digits expected by https://api.whatsapp.com/send?phone=<digits>.
     */
    fun normalizePhoneForWhatsApp(rawPhone: String): String {
        val cleaned = rawPhone.trim().filter { it.isDigit() || it == '+' }
        val digitsOnly = cleaned.filter { it.isDigit() }
        if (digitsOnly.isEmpty()) return ""
        return when {
            cleaned.startsWith("+") -> digitsOnly
            digitsOnly.startsWith("00") -> digitsOnly.drop(2)
            digitsOnly.startsWith("03") && digitsOnly.length == 11 -> "92" + digitsOnly.drop(1)
            digitsOnly.startsWith("3") && digitsOnly.length == 10 -> "92$digitsOnly"
            digitsOnly.startsWith("0") && digitsOnly.length >= 9 -> digitsOnly.drop(1)
            else -> digitsOnly
        }
    }

    fun lookupAndResolve(context: Context, query: String): ContactResolution {
        if (!hasContactsPermission(context)) {
            return ContactResolution.PermissionMissing
        }
        val contacts = queryContacts(context)
        return resolveContactFromList(query, contacts)
    }

    fun queryContacts(context: Context): List<ResolvedContact> {
        if (!hasContactsPermission(context)) return emptyList()
        val results = mutableListOf<ResolvedContact>()
        val seenKeys = hashSetOf<String>()

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE
        )

        runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY} ASC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.CONTACT_ID)
                val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)

                while (cursor.moveToNext()) {
                    val contactId = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else ""
                    val name = if (nameIdx >= 0) cursor.getString(nameIdx)?.trim().orEmpty() else ""
                    val rawNum = if (numIdx >= 0) cursor.getString(numIdx)?.trim().orEmpty() else ""
                    if (name.isBlank() || rawNum.isBlank()) continue
                    val normalizedNum = normalizePhoneDigits(rawNum)
                    if (normalizedNum.count { it.isDigit() } < 3) continue
                    val dedupKey = "${name.lowercase(Locale.ROOT)}|${normalizedNum.takeLast(9)}"
                    if (!seenKeys.add(dedupKey)) continue

                    val phoneType = if (typeIdx >= 0) {
                        when (cursor.getInt(typeIdx)) {
                            ContactsContract.CommonDataKinds.Phone.TYPE_HOME -> "Home"
                            ContactsContract.CommonDataKinds.Phone.TYPE_WORK -> "Work"
                            else -> "Mobile"
                        }
                    } else {
                        "Mobile"
                    }

                    results.add(
                        ResolvedContact(
                            id = contactId.ifBlank { dedupKey },
                            displayName = name,
                            phoneNumber = normalizedNum,
                            phoneTypeLabel = phoneType
                        )
                    )
                }
            }
        }
        return results
    }

    fun resolveContactFromList(
        query: String,
        contacts: List<ResolvedContact>
    ): ContactResolution {
        val cleanQuery = query.trim().lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
        if (cleanQuery.isBlank() || contacts.isEmpty()) {
            return ContactResolution.NotFound(query.trim())
        }

        // Direct phone number input
        if (cleanQuery.count { it.isDigit() } >= 5) {
            val queryDigits = cleanQuery.filter { it.isDigit() }
            val matchedByNum = contacts.filter {
                val cDigits = it.phoneNumber.filter { ch -> ch.isDigit() }
                cDigits.endsWith(queryDigits.takeLast(9)) || cDigits == queryDigits
            }
            if (matchedByNum.size == 1) return ContactResolution.ExactMatch(matchedByNum.first())
            if (matchedByNum.size > 1) return ContactResolution.Ambiguous(query.trim(), matchedByNum.take(5))
        }

        // 1. Exact full-name match
        val exactMatches = contacts.filter {
            it.displayName.trim().lowercase(Locale.ROOT) == cleanQuery
        }
        if (exactMatches.size == 1) {
            return ContactResolution.ExactMatch(exactMatches.first())
        }
        if (exactMatches.size > 1) {
            return ContactResolution.Ambiguous(query.trim(), exactMatches.take(5))
        }

        // 2. Score whole-word, prefix, and substring matches
        val scored = contacts.mapNotNull { contact ->
            val score = scoreContact(cleanQuery, contact.displayName)
            if (score > 0) contact to score else null
        }.sortedWith(
            compareByDescending<Pair<ResolvedContact, Int>> { it.second }
                .thenBy { it.first.displayName.length }
                .thenBy { it.first.displayName.lowercase(Locale.ROOT) }
        )

        if (scored.isEmpty()) {
            return ContactResolution.NotFound(query.trim())
        }

        val topScore = scored.first().second
        val topTier = scored.filter { it.second >= topScore - 10 }.map { it.first }

        return if (topTier.size == 1) {
            ContactResolution.ExactMatch(topTier.first())
        } else {
            ContactResolution.Ambiguous(query.trim(), topTier.take(5))
        }
    }

    fun parseDisambiguationReply(
        rawReply: String,
        candidates: List<ResolvedContact>
    ): ResolvedContact? {
        if (candidates.isEmpty()) return null
        val trimmed = rawReply.trim().trimEnd('.', '!', '?', '۔')
        val lower = trimmed.lowercase(Locale.ROOT)

        val ordinalIdx = when (lower) {
            "1", "one", "first", "1st", "pehla", "pehli", "پہلا", "پہلی" -> 0
            "2", "two", "second", "2nd", "doosra", "dosra", "doosri", "dosri", "دوسرا", "دوسری" -> 1
            "3", "three", "third", "3rd", "teesra", "teesri", "تیسرا", "تیسری" -> 2
            "4", "four", "fourth", "4th", "chautha", "چوتھا" -> 3
            "5", "five", "fifth", "5th" -> 4
            else -> lower.toIntOrNull()?.minus(1)
        }
        if (ordinalIdx != null && ordinalIdx in candidates.indices) {
            return candidates[ordinalIdx]
        }

        return when (val match = resolveContactFromList(trimmed, candidates)) {
            is ContactResolution.ExactMatch -> match.contact
            else -> null
        }
    }

    private fun scoreContact(queryLower: String, displayName: String): Int {
        val nameLower = displayName.trim().lowercase(Locale.ROOT)
        val tokens = nameLower.split(Regex("[\\s._-]+")).filter { it.isNotBlank() }
        val queryTokens = queryLower.split(Regex("[\\s._-]+")).filter { it.isNotBlank() }
        return when {
            nameLower == queryLower -> 100
            nameLower.startsWith("$queryLower ") -> 85
            tokens.any { it == queryLower } -> 80
            queryTokens.size > 1 && queryTokens.all { qt -> tokens.any { it.startsWith(qt) } } -> 75
            nameLower.startsWith(queryLower) -> 65
            queryLower.length >= 2 && nameLower.contains(queryLower) -> 55
            else -> 0
        }
    }
}
