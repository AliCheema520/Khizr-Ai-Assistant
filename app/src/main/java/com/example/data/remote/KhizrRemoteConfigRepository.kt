package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.data.ai.KhizrAiRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Runtime configuration hydrated from Firestore `/config/app_config` (read-only for signed-in
 * users via existing `firestore.rules`, zero new Firebase products or paid APIs required).
 *
 * Allows model IDs, feature flags, future authenticated AI proxy URL, and billing display
 * metadata to be updated server-side without rebuilding the Android APK.
 */
data class KhizrRemoteAppConfig(
    val primaryChatModel: String = KhizrAiRepository.PRIMARY_CHAT_MODEL,
    val fallbackChatModel: String = KhizrAiRepository.FALLBACK_CHAT_MODEL,
    val imageModel: String = DEFAULT_IMAGE_MODEL,
    val primaryTtsModel: String = DEFAULT_PRIMARY_TTS_MODEL,
    val fallbackTtsModel: String = DEFAULT_FALLBACK_TTS_MODEL,
    /**
     * Empty while the authenticated backend AI proxy is NOT deployed.
     * Only validated `https://` URLs are accepted from remote config.
     */
    val aiProxyBaseUrl: String = "",
    val proxyEnabled: Boolean = false,
    val monthlyPriceUsdCents: Int = APPROVED_MONTHLY_PRICE_USD_CENTS,
    val yearlyPriceUsdCents: Int = APPROVED_YEARLY_PRICE_USD_CENTS,
    val lifetimePriceUsdCents: Int = APPROVED_LIFETIME_PRICE_USD_CENTS,
    /**
     * Credit allowances remain null until explicitly approved by the owner.
     * Never invent unapproved defaults.
     */
    val monthlyCreditAllowance: Int? = null,
    val yearlyCreditAllowance: Int? = null,
    val lifetimeCreditAllowance: Int? = null,
    val lifetimeCreditRenewalPolicy: String = POLICY_PENDING_APPROVAL,
    val paymentIntegrationStatus: String = POLICY_PENDING,
    val customerFreePlanEnabled: Boolean = false,
    val source: String = SOURCE_BUILT_IN_DEFAULTS,
    val isFromCache: Boolean = false
) {
    val isProxyConfigured: Boolean
        get() = proxyEnabled && isSafeHttpsBaseUrl(aiProxyBaseUrl)

    val modeSummaryLabel: String
        get() = if (isProxyConfigured) {
            "Backend AI Proxy (Configured)"
        } else {
            "Direct Firebase AI Logic (Proxy pending deployment)"
        }

    companion object {
        const val CONFIG_COLLECTION = "config"
        const val APP_CONFIG_DOC_ID = "app_config"
        const val DEFAULT_IMAGE_MODEL = "gemini-nano-banana-2.1"
        const val DEFAULT_PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
        const val DEFAULT_FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"

        const val APPROVED_MONTHLY_PRICE_USD_CENTS = 2000
        const val APPROVED_YEARLY_PRICE_USD_CENTS = 9000
        const val APPROVED_LIFETIME_PRICE_USD_CENTS = 35000

        const val POLICY_PENDING_APPROVAL = "PENDING_APPROVAL"
        const val POLICY_PENDING = "PENDING"
        const val SOURCE_BUILT_IN_DEFAULTS = "built_in_defaults"
        const val SOURCE_FIRESTORE_CONFIG = "firestore_config"

        fun isSafeHttpsBaseUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            return trimmed.startsWith("https://") &&
                trimmed.length > "https://".length &&
                !trimmed.contains(" ") &&
                !trimmed.contains("\n") &&
                !trimmed.contains("\r")
        }
    }
}

/**
 * Read-only observer/fetcher for `/config/app_config`.
 * Never reads `/config/owner` (which remains strictly locked in `firestore.rules`) and never writes.
 */
class KhizrRemoteConfigRepository private constructor(
    dbProvider: () -> FirebaseFirestore,
    authProvider: () -> FirebaseAuth
) {
    constructor(
        db: FirebaseFirestore,
        auth: FirebaseAuth = Firebase.auth
    ) : this(
        dbProvider = { db },
        authProvider = { auth }
    )

    constructor(context: Context) : this(
        dbProvider = {
            val appCtx = context.applicationContext
            if (FirebaseApp.getApps(appCtx).isEmpty()) {
                FirebaseApp.initializeApp(appCtx)
            }
            FirebaseFirestore.getInstance(
                appCtx.getString(R.string.firestore_database_id)
            )
        },
        authProvider = { Firebase.auth }
    )

    private val db: FirebaseFirestore by lazy(dbProvider)
    private val auth: FirebaseAuth by lazy(authProvider)

    fun observeConfig(): Flow<KhizrRemoteAppConfig> {
        val ref = db.collection(KhizrRemoteAppConfig.CONFIG_COLLECTION)
            .document(KhizrRemoteAppConfig.APP_CONFIG_DOC_ID)

        return ref.snapshots()
            .map { snapshot ->
                parseConfigSnapshot(snapshot)
            }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(KhizrRemoteAppConfig())
            }
    }

    suspend fun fetchConfig(): KhizrRemoteAppConfig {
        if (auth.currentUser == null) return KhizrRemoteAppConfig()
        return try {
            val snapshot = db.collection(KhizrRemoteAppConfig.CONFIG_COLLECTION)
                .document(KhizrRemoteAppConfig.APP_CONFIG_DOC_ID)
                .get()
                .await()
            parseConfigSnapshot(snapshot)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            KhizrRemoteAppConfig()
        }
    }

    companion object {
        internal fun parseConfigSnapshot(snapshot: DocumentSnapshot?): KhizrRemoteAppConfig {
            if (snapshot == null || !snapshot.exists()) {
                return KhizrRemoteAppConfig()
            }
            return parseConfigMap(
                data = snapshot.data,
                isFromCache = snapshot.metadata.isFromCache
            )
        }

        internal fun parseConfigMap(
            data: Map<String, Any?>?,
            isFromCache: Boolean = false
        ): KhizrRemoteAppConfig {
            if (data == null) return KhizrRemoteAppConfig()

            fun nonBlankString(key: String, fallback: String): String {
                return (data[key] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: fallback
            }

            fun positiveIntOrNull(key: String): Int? {
                val value = (data[key] as? Number)?.toInt() ?: return null
                return value.takeIf { it > 0 }
            }

            val rawProxyUrl = (data["aiProxyBaseUrl"] as? String)?.trim().orEmpty()
            val validatedProxyUrl = if (KhizrRemoteAppConfig.isSafeHttpsBaseUrl(rawProxyUrl)) {
                rawProxyUrl.trimEnd('/')
            } else {
                ""
            }
            val proxyEnabled = (data["proxyEnabled"] as? Boolean) == true &&
                validatedProxyUrl.isNotEmpty()

            return KhizrRemoteAppConfig(
                primaryChatModel = nonBlankString("primaryChatModel", KhizrAiRepository.PRIMARY_CHAT_MODEL),
                fallbackChatModel = nonBlankString("fallbackChatModel", KhizrAiRepository.FALLBACK_CHAT_MODEL),
                imageModel = nonBlankString("imageModel", KhizrRemoteAppConfig.DEFAULT_IMAGE_MODEL),
                primaryTtsModel = nonBlankString("primaryTtsModel", KhizrRemoteAppConfig.DEFAULT_PRIMARY_TTS_MODEL),
                fallbackTtsModel = nonBlankString("fallbackTtsModel", KhizrRemoteAppConfig.DEFAULT_FALLBACK_TTS_MODEL),
                aiProxyBaseUrl = validatedProxyUrl,
                proxyEnabled = proxyEnabled,
                // Approved prices default strictly to $20 / $90 / $350; ignore any non-positive values.
                monthlyPriceUsdCents = positiveIntOrNull("monthlyPriceUsdCents")
                    ?: KhizrRemoteAppConfig.APPROVED_MONTHLY_PRICE_USD_CENTS,
                yearlyPriceUsdCents = positiveIntOrNull("yearlyPriceUsdCents")
                    ?: KhizrRemoteAppConfig.APPROVED_YEARLY_PRICE_USD_CENTS,
                lifetimePriceUsdCents = positiveIntOrNull("lifetimePriceUsdCents")
                    ?: KhizrRemoteAppConfig.APPROVED_LIFETIME_PRICE_USD_CENTS,
                // Never invent credit allowances; remain null unless explicitly published server-side.
                monthlyCreditAllowance = positiveIntOrNull("monthlyCreditAllowance"),
                yearlyCreditAllowance = positiveIntOrNull("yearlyCreditAllowance"),
                lifetimeCreditAllowance = positiveIntOrNull("lifetimeCreditAllowance"),
                lifetimeCreditRenewalPolicy = nonBlankString(
                    "lifetimeCreditRenewalPolicy",
                    KhizrRemoteAppConfig.POLICY_PENDING_APPROVAL
                ),
                paymentIntegrationStatus = nonBlankString(
                    "paymentIntegrationStatus",
                    KhizrRemoteAppConfig.POLICY_PENDING
                ),
                // Customer free plan is disabled by policy.
                customerFreePlanEnabled = false,
                source = KhizrRemoteAppConfig.SOURCE_FIRESTORE_CONFIG,
                isFromCache = isFromCache
            )
        }
    }
}
