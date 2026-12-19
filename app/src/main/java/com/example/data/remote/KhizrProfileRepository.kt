package com.example.data.remote

import android.content.Context
import com.example.R
import com.example.model.KhizrUserProfile
import com.example.model.KhizrVoiceCatalog
import com.example.model.LanguageMode
import com.example.model.ResponseStyle
import com.example.model.VoiceGender
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Owner-isolated Firestore repository for KHIZR personal profiles & synced voice preferences
 * under `/users/{userId}` on the provisioned enterprise database.
 */
class KhizrProfileRepository private constructor(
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

    private fun requireSignedInUser(expectedUserId: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing profile settings.")
        check(currentUid == expectedUserId) {
            "Signed-in account changed; refusing cross-account profile operation."
        }
        return currentUid
    }

    fun observeUserProfile(userId: String): Flow<KhizrUserProfile?> {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val docRef = db.collection("users").document(userId)
        return docRef.snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(
                        KhizrUserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) {
                    throw error
                }
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(toLog, OperationType.GET, docRef.path)
                }
                throw error
            }
    }

    suspend fun getUserProfile(userId: String): Result<KhizrUserProfile?> {
        val path = "users/$userId"
        return try {
            requireSignedInUser(userId)
            val snap = db.collection("users").document(userId).get().await()
            val profile = if (snap.exists()) {
                snap.toObject(
                    KhizrUserProfile::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            } else {
                null
            }
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun saveUserProfile(
        profile: KhizrUserProfile,
        clearProfilePicture: Boolean = false
    ): Result<Unit> {
        val path = "users/${profile.userId}"
        return try {
            val uid = requireSignedInUser(profile.userId)
            validateProfileInputs(profile)
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(profile.toUpdatePayload(clearProfilePicture = clearProfilePicture)).await()
            } else {
                docRef.set(profile.copy(userId = uid).toCreatePayload()).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateVoiceAndLanguagePreferences(
        userId: String,
        languageMode: LanguageMode,
        voiceId: String,
        voiceGender: VoiceGender,
        voiceRate: Float,
        voicePitch: Float,
        autoSpeak: Boolean,
        responseStyle: ResponseStyle
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireSignedInUser(userId)
            require(KhizrVoiceCatalog.isValidPair(voiceId, voiceGender)) {
                "Selected voice '$voiceId' does not match gender '${voiceGender.code}'."
            }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                return Result.success(Unit)
            }
            docRef.update(
                mapOf(
                    "preferredLanguage" to languageMode.code,
                    "preferredVoiceId" to voiceId,
                    "preferredVoiceGender" to voiceGender.code,
                    "voiceRate" to voiceRate.toDouble().coerceIn(0.70, 1.30),
                    "voicePitch" to voicePitch.toDouble().coerceIn(0.55, 1.20),
                    "autoSpeak" to autoSpeak,
                    "responseStyle" to responseStyle.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateThemeCustomization(
        userId: String,
        customization: com.example.ui.theme.KhizrThemeCustomization,
        entitlementState: com.example.ui.theme.KhizrEntitlementState
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireSignedInUser(userId)
            require(entitlementState.isThemeUnlocked(customization.themeId)) {
                "Theme '${customization.themeId.displayName}' requires an active server-side Premium entitlement."
            }
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                return Result.success(Unit)
            }
            docRef.update(
                mapOf(
                    "themeConfig" to customization.toFirestoreMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun validateProfileInputs(profile: KhizrUserProfile) {
        val fullName = profile.fullName.trim()
        val displayName = profile.preferredDisplayName.trim()
        require(fullName.length in 1..80) {
            "Full name must be between 1 and 80 characters."
        }
        require(displayName.length in 1..40) {
            "Preferred display name must be between 1 and 40 characters."
        }
        val gender = VoiceGender.fromCode(profile.preferredVoiceGender)
        require(KhizrVoiceCatalog.isValidPair(profile.preferredVoiceId, gender)) {
            "Voice selection must match the chosen Male or Female voice category."
        }
        val photo = profile.profilePictureData?.trim()
        if (!photo.isNullOrEmpty()) {
            require(photo.length <= 140_000) {
                "Profile picture is too large to sync; please pick a smaller image."
            }
            require(
                photo.startsWith("https://") ||
                    photo.startsWith("data:image/jpeg;base64,") ||
                    photo.startsWith("data:image/png;base64,") ||
                    photo.startsWith("data:image/webp;base64,")
            ) {
                "Unsupported profile picture format."
            }
        }
    }
}
