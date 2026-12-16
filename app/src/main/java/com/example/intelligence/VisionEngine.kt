package com.example.intelligence

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.example.data.ai.AttachmentLoadResult
import com.example.data.ai.KhizrAiRepository
import com.example.data.ai.KhizrImageRepository
import com.example.data.ai.KhizrMediaDocumentHelper
import com.example.model.LanguageMode
import com.example.model.ResponseStyle

/**
 * Phase 2 — Vision Engine:
 * Provides Camera/Photo, Video, and Document understanding strictly when the user
 * explicitly activates analysis (never captures or inspects visuals/screen in background).
 */
class VisionEngine(
    private val context: Context,
    private val aiRepository: KhizrAiRepository,
    private val imageRepository: KhizrImageRepository,
    private val securityEngine: SecurityEngine
) {
    private val appContext = context.applicationContext

    fun verifyExplicitActivation(explicitlyActivated: Boolean, operationName: String): Result<Unit> {
        val check = SecurityPolicyEvaluator.isExplicitActivationSatisfied(explicitlyActivated, operationName)
        if (check.isFailure) {
            securityEngine.recordAction(
                category = "VISION_PRIVACY",
                actionName = operationName,
                outcome = SecurityActionOutcome.BLOCKED_PERMISSION,
                detail = check.exceptionOrNull()?.message ?: "Blocked background vision access"
            )
        }
        return check
    }

    suspend fun generateImage(prompt: String, explicitlyActivated: Boolean = true): Bitmap {
        verifyExplicitActivation(explicitlyActivated, "IMAGE_GENERATION").getOrThrow()
        val bmp = imageRepository.generateImage(prompt)
        securityEngine.recordAction(
            category = "VISION",
            actionName = "IMAGE_GENERATION",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = "Generated image for \"${prompt.take(40)}\""
        )
        return bmp
    }

    suspend fun editPhoto(
        bitmap: Bitmap,
        instruction: String,
        explicitlyActivated: Boolean = true
    ): Bitmap {
        verifyExplicitActivation(explicitlyActivated, "PHOTO_EDITING").getOrThrow()
        val bmp = imageRepository.editImage(bitmap, instruction)
        securityEngine.recordAction(
            category = "VISION",
            actionName = "PHOTO_EDITING",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = "Edited photo: \"${instruction.take(40)}\""
        )
        return bmp
    }

    suspend fun analyzePhoto(
        bitmap: Bitmap,
        question: String,
        languageMode: LanguageMode,
        responseStyle: ResponseStyle,
        explicitlyActivated: Boolean = true,
        onPartialUpdate: (String) -> Unit
    ): String {
        verifyExplicitActivation(explicitlyActivated, "ANALYZE_PHOTO").getOrThrow()
        securityEngine.recordAction(
            category = "VISION",
            actionName = "ANALYZE_PHOTO",
            outcome = SecurityActionOutcome.EXECUTED,
            detail = "Analyzed user-selected photo"
        )
        return aiRepository.analyzeImageWithGemini(
            bitmap = bitmap,
            question = question,
            languageMode = languageMode,
            responseStyle = responseStyle,
            onPartialUpdate = onPartialUpdate
        )
    }

    suspend fun loadVideo(uri: Uri, explicitlyActivated: Boolean = true): AttachmentLoadResult {
        verifyExplicitActivation(explicitlyActivated, "LOAD_VIDEO").getOrElse { err ->
            return AttachmentLoadResult.Error(err.localizedMessage ?: "Explicit user activation required.")
        }
        return KhizrMediaDocumentHelper.loadVideoFromUri(appContext, uri)
    }

    suspend fun loadDocument(uri: Uri, explicitlyActivated: Boolean = true): AttachmentLoadResult {
        verifyExplicitActivation(explicitlyActivated, "LOAD_DOCUMENT").getOrElse { err ->
            return AttachmentLoadResult.Error(err.localizedMessage ?: "Explicit user activation required.")
        }
        return KhizrMediaDocumentHelper.loadDocumentFromUri(appContext, uri)
    }
}
