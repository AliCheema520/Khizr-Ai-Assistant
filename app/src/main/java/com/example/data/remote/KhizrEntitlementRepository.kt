package com.example.data.remote

import android.content.Context
import android.os.Build
import com.example.R
import java.util.UUID
import com.example.ui.theme.KhizrEntitlementState
import com.example.ui.theme.KhizrThemeId
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Reads server-managed premium theme entitlements (`/entitlements/{userId}`) and
 * subscription records (`/subscriptions/{userId}`).
 * Client code NEVER writes to `/entitlements` or `/subscriptions`; upgrades happen
 * exclusively via server-side payment webhooks / Firebase Admin SDK.
 * Also registers non-privileged device heartbeat info under `/users/{userId}/devices/{deviceId}`.
 */
class KhizrEntitlementRepository private constructor(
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

    fun observeEntitlement(userId: String): Flow<KhizrEntitlementState> {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val entRef = db.collection("entitlements").document(userId)
        val subRef = db.collection("subscriptions").document(userId)

        val entFlow = entRef.snapshots().catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            if (firestoreError != null && auth.currentUser?.uid == userId) {
                handleFirestoreError(firestoreError, OperationType.GET, entRef.path)
            }
            throw error
        }

        val subFlow: Flow<DocumentSnapshot?> = subRef.snapshots()
            .map<DocumentSnapshot, DocumentSnapshot?> { it }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(null)
            }

        return combine(entFlow, subFlow) { entSnap, subSnap ->
            parseSubscriptionAndEntitlement(
                entitlementSnap = entSnap,
                subscriptionSnap = subSnap,
                nowMillis = System.currentTimeMillis()
            )
        }.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) {
                throw error
            }
            emit(
                KhizrEntitlementState(
                    tier = "NONE",
                    planCode = "NONE",
                    status = "OFFLINE_FALLBACK",
                    premiumThemesUnlocked = false,
                    unlockedThemeIds = emptySet(),
                    isLoading = false,
                    source = "server_error",
                    usageLimit = null,
                    isUnlimitedCredits = false,
                    creditAllowancePending = true,
                    isOfflineFallback = true,
                    errorMessage = firestoreError?.localizedMessage ?: error.localizedMessage
                )
            )
        }
    }

    suspend fun refreshEntitlement(userId: String): Result<KhizrEntitlementState> {
        if (userId.isBlank()) {
            return Result.success(KhizrEntitlementState())
        }
        val path = "entitlements/$userId"
        return try {
            val currentUid = auth.currentUser?.uid
                ?: throw IllegalStateException("Please sign in with Google before checking subscriptions.")
            check(currentUid == userId) { "Refusing cross-user entitlement lookup." }
            val entSnap = db.collection("entitlements").document(userId).get().await()
            val subSnap = runCatching { db.collection("subscriptions").document(userId).get().await() }.getOrNull()
            val walletSnap = runCatching { db.collection("credit_wallets").document(userId).get().await() }.getOrNull()
            Result.success(
                parseSubscriptionAndEntitlement(
                    entitlementSnap = entSnap,
                    subscriptionSnap = subSnap,
                    walletSnap = walletSnap,
                    nowMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun syncCurrentDevice(
        context: Context,
        userId: String
    ): Result<Int> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.success(1)
        }
        return try {
            val deviceId = resolveStableDeviceId(context)
            val now = System.currentTimeMillis()
            val appVersion = runCatching {
                val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
                pInfo.versionName ?: "1.0"
            }.getOrDefault("1.0")
            val payload = mapOf(
                "deviceId" to deviceId,
                "deviceName" to "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                "platform" to "android",
                "appVersion" to appVersion,
                "lastSeenAt" to now
            )
            val devicesCol = db.collection("users").document(userId).collection("devices")
            devicesCol.document(deviceId).set(payload, SetOptions.merge()).await()
            val activeCount = runCatching {
                devicesCol.get().await().size().coerceAtLeast(1)
            }.getOrDefault(1)
            Result.success(activeCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun resolveStableDeviceId(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(
            DEVICE_IDENTITY_PREFS,
            Context.MODE_PRIVATE
        )
        val existing = prefs.getString(KEY_INSTALL_DEVICE_ID, null)?.trim().orEmpty()
        if (INSTALL_DEVICE_ID_REGEX.matches(existing)) {
            return existing
        }
        val created = generateInstallDeviceId()
        prefs.edit().putString(KEY_INSTALL_DEVICE_ID, created).apply()
        return created
    }

    companion object {
        private const val DEVICE_IDENTITY_PREFS = "khizr_device_identity"
        private const val KEY_INSTALL_DEVICE_ID = "install_device_id"
        private val INSTALL_DEVICE_ID_REGEX = Regex("^inst_[a-zA-Z0-9]{24}$")

        internal fun generateInstallDeviceId(): String {
            return "inst_${UUID.randomUUID().toString().replace("-", "").take(24)}"
        }

        fun parseEntitlementSnapshot(snapshot: DocumentSnapshot): KhizrEntitlementState {
            return parseSubscriptionAndEntitlement(
                entitlementSnap = snapshot,
                subscriptionSnap = null,
                nowMillis = System.currentTimeMillis()
            )
        }

        fun parseSubscriptionAndEntitlement(
            entitlementSnap: DocumentSnapshot?,
            subscriptionSnap: DocumentSnapshot?,
            walletSnap: DocumentSnapshot? = null,
            nowMillis: Long = System.currentTimeMillis()
        ): KhizrEntitlementState {
            return parseSubscriptionAndEntitlementMaps(
                entitlementData = if (entitlementSnap?.exists() == true) entitlementSnap.data else null,
                subscriptionData = if (subscriptionSnap?.exists() == true) subscriptionSnap.data else null,
                walletData = if (walletSnap?.exists() == true) walletSnap.data else null,
                isFromCache = entitlementSnap?.metadata?.isFromCache == true,
                nowMillis = nowMillis
            )
        }

        internal fun parseSubscriptionAndEntitlementMaps(
            entitlementData: Map<String, Any?>?,
            subscriptionData: Map<String, Any?>?,
            walletData: Map<String, Any?>? = null,
            isFromCache: Boolean = false,
            nowMillis: Long = System.currentTimeMillis()
        ): KhizrEntitlementState {
            val entExists = entitlementData != null
            val subExists = subscriptionData != null
            if (!entExists && !subExists) {
                return KhizrEntitlementState(
                    tier = "NONE",
                    planCode = "NONE",
                    status = "SUBSCRIPTION_REQUIRED",
                    premiumThemesUnlocked = false,
                    unlockedThemeIds = emptySet(),
                    isLoading = false,
                    source = "server_default",
                    usageUsed = 0,
                    usageLimit = null,
                    isUnlimitedCredits = false,
                    creditAllowancePending = true,
                    lifetimeCreditPolicy = "PENDING_APPROVAL",
                    paymentIntegrationStatus = "PENDING",
                    maxDevices = 1
                )
            }

            fun extractEpochMillis(map: Map<String, Any?>?, numKey: String, tsKey: String): Long? {
                val numVal = (map?.get(numKey) as? Number)?.toLong()
                if (numVal != null) return numVal
                val ts = map?.get(tsKey)
                return if (ts is com.google.firebase.Timestamp) ts.toDate().time else null
            }

            val rawEntTier = (entitlementData?.get("tier") as? String)?.uppercase().orEmpty()
            val isOwner = (entitlementData?.get("isOwner") as? Boolean) == true || rawEntTier == "OWNER"
            if (isOwner) {
                val usageUsed = ((subscriptionData?.get("usageUsed") as? Number)
                    ?: (entitlementData?.get("usageUsed") as? Number))?.toInt() ?: 0
                val maxDevices = ((subscriptionData?.get("maxDevices") as? Number)
                    ?: (entitlementData?.get("maxDevices") as? Number))?.toInt() ?: 5
                val purchasedAt = extractEpochMillis(subscriptionData, "purchasedAtMillis", "purchasedAt")
                    ?: extractEpochMillis(entitlementData, "purchasedAtMillis", "purchasedAt")
                return KhizrEntitlementState(
                    tier = "OWNER",
                    planCode = "OWNER",
                    status = "OWNER_ACTIVE",
                    purchasedAtMillis = purchasedAt,
                    expiresAtMillis = null,
                    isLifetime = true,
                    isOwner = true,
                    premiumThemesUnlocked = true,
                    unlockedThemeIds = emptySet(),
                    isLoading = false,
                    source = "firestore_owner",
                    usageUsed = usageUsed,
                    usageLimit = null,
                    isUnlimitedCredits = true,
                    creditAllowancePending = false,
                    lifetimeCreditPolicy = "UNLIMITED_OWNER",
                    paymentIntegrationStatus = "PENDING",
                    maxDevices = maxDevices,
                    isOfflineFallback = isFromCache
                )
            }

            val paidTiers = setOf("PREMIUM", "PRO", "VIP", "FOUNDER", "MONTHLY", "YEARLY", "LIFETIME")
            val hardBlockedStatuses = setOf("REVOKED", "SUSPENDED", "PAST_DUE", "UNPAID", "PAUSED")
            val blockedStatuses = hardBlockedStatuses + setOf("EXPIRED", "CANCELLED", "CANCELED")

            val rawPlan = ((subscriptionData?.get("planCode") as? String)
                ?: (entitlementData?.get("planCode") as? String)
                ?: (entitlementData?.get("tier") as? String)
                ?: "NONE").uppercase()
            val rawTier = rawEntTier.ifBlank { rawPlan }
            val rawSubStatus = (subscriptionData?.get("status") as? String)?.uppercase()
            val rawEntStatus = (entitlementData?.get("status") as? String)?.uppercase()
            val rawStatus = rawSubStatus ?: rawEntStatus ?: "SUBSCRIPTION_REQUIRED"
            val isLifetime = (subscriptionData?.get("isLifetime") as? Boolean) == true ||
                (entitlementData?.get("isLifetime") as? Boolean) == true ||
                rawPlan == "LIFETIME" ||
                rawTier == "LIFETIME"
            val purchasedAt = extractEpochMillis(subscriptionData, "purchasedAtMillis", "purchasedAt")
                ?: extractEpochMillis(entitlementData, "purchasedAtMillis", "purchasedAt")
            val subExpiresAt = extractEpochMillis(subscriptionData, "expiresAtMillis", "expiresAt")
            val entExpiresAt = extractEpochMillis(entitlementData, "expiresAtMillis", "expiresAt")
            val expiresAt = subExpiresAt ?: entExpiresAt

            val entUnlocked = (entitlementData?.get("premiumThemesUnlocked") as? Boolean) == true
            val hardBlockedStatus = listOfNotNull(rawSubStatus, rawEntStatus)
                .firstOrNull { it in hardBlockedStatuses }
            val isRevoked = hardBlockedStatus == "REVOKED"
            val hasBlockedStatus = rawSubStatus in blockedStatuses || rawEntStatus in blockedStatuses
            val hasExpiredTimestamp = (subExpiresAt != null && subExpiresAt <= nowMillis) ||
                (entExpiresAt != null && entExpiresAt <= nowMillis)

            val isExpired = hardBlockedStatus != null || (
                !isLifetime && (
                    hasBlockedStatus ||
                        (hasExpiredTimestamp && (rawPlan !in setOf("NONE", "FREE") || entUnlocked || rawTier in paidTiers))
                    )
                )

            val hasPaidEntitlement = !isExpired && (
                entUnlocked ||
                    rawTier in paidTiers ||
                    rawPlan in setOf("MONTHLY", "YEARLY", "LIFETIME")
                )

            val rawThemes = entitlementData?.get("unlockedThemeIds") as? List<*>
            val parsedThemeIds = if (isExpired || !hasPaidEntitlement) {
                emptySet()
            } else {
                rawThemes
                    ?.mapNotNull { item -> (item as? String)?.let { KhizrThemeId.fromCode(it) } }
                    ?.toSet()
                    ?: emptySet()
            }

            // No free customer plan: legacy "FREE" or expired states resolve to "NONE".
            val normalizedRawPlan = if (rawPlan == "FREE") "NONE" else rawPlan
            val effectivePlan = if (isExpired || !hasPaidEntitlement) "NONE" else normalizedRawPlan
            val effectiveTier = if (isExpired || !hasPaidEntitlement) {
                "NONE"
            } else {
                rawTier.takeIf { it !in setOf("NONE", "FREE") } ?: effectivePlan
            }

            val usageUsed = ((walletData?.get("usageUsed") as? Number)
                ?: (subscriptionData?.get("usageUsed") as? Number)
                ?: (entitlementData?.get("usageUsed") as? Number))?.toInt()?.coerceAtLeast(0) ?: 0
            // Never invent unapproved credit allowances; only read positive server-configured limits.
            val serverUsageLimit = ((walletData?.get("usageLimit") as? Number)
                ?: (walletData?.get("creditLimit") as? Number)
                ?: (subscriptionData?.get("usageLimit") as? Number)
                ?: (entitlementData?.get("usageLimit") as? Number))?.toInt()?.takeIf { it > 0 }
            val lifetimePolicy = ((subscriptionData?.get("lifetimeCreditPolicy") as? String)
                ?: (entitlementData?.get("lifetimeCreditPolicy") as? String))
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: "PENDING_APPROVAL"
            val maxDevices = ((subscriptionData?.get("maxDevices") as? Number)
                ?: (entitlementData?.get("maxDevices") as? Number))?.toInt()
                ?: when (effectivePlan) {
                    "LIFETIME" -> 5
                    "YEARLY" -> 3
                    "MONTHLY" -> 2
                    else -> 1
                }

            val effectiveStatus = when {
                hardBlockedStatus != null -> hardBlockedStatus
                isRevoked -> "REVOKED"
                isLifetime -> "LIFETIME_ACTIVE"
                isExpired -> "EXPIRED"
                !hasPaidEntitlement -> "SUBSCRIPTION_REQUIRED"
                else -> rawStatus
            }

            return KhizrEntitlementState(
                tier = effectiveTier,
                planCode = effectivePlan,
                status = effectiveStatus,
                purchasedAtMillis = purchasedAt,
                expiresAtMillis = if (isLifetime) null else expiresAt,
                isLifetime = isLifetime,
                isOwner = false,
                premiumThemesUnlocked = hasPaidEntitlement,
                unlockedThemeIds = parsedThemeIds,
                isLoading = false,
                source = if (subExists) "firestore_subscription" else "firestore_entitlements",
                usageUsed = usageUsed,
                usageLimit = serverUsageLimit,
                isUnlimitedCredits = false,
                creditAllowancePending = serverUsageLimit == null,
                lifetimeCreditPolicy = lifetimePolicy,
                paymentIntegrationStatus = "PENDING",
                maxDevices = maxDevices,
                isOfflineFallback = isFromCache
            )
        }
    }
}
