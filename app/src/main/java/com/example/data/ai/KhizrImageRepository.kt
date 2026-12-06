package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream

private const val TAG = "KhizrImageRepository"

sealed interface KhizrImageState {
    data object Idle : KhizrImageState
    data object Loading : KhizrImageState
    data class Success(val bitmap: Bitmap, val savedPath: String, val caption: String) : KhizrImageState
    data class Error(val message: String) : KhizrImageState
}

/**
 * Runtime AI image generation & photo editing backed by Firebase AI Logic (`gemini-nano-banana-2.1`).
 * Never produces synthetic/mock Canvas placeholders — surfaces real SDK/quota/network errors cleanly.
 */
class KhizrImageRepository {

    private val imageModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            },
            requestOptions = RequestOptions(timeoutInMillis = 60_000L)
        )
    }

    suspend fun generateImage(prompt: String): Bitmap = withContext(Dispatchers.IO) {
        val cleanPrompt = prompt.trim()
        require(cleanPrompt.isNotEmpty()) { "Please enter an image description first." }

        val response = withTimeout(60_000L) {
            imageModel.generateContent(cleanPrompt)
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        imagePart?.image
            ?: throw IllegalStateException("Gemini did not return an image for this prompt. Try refining the description or check Firebase Blaze quota.")
    }

    suspend fun editImage(inputBitmap: Bitmap, instruction: String): Bitmap = withContext(Dispatchers.IO) {
        val cleanInstruction = instruction.trim()
        require(cleanInstruction.isNotEmpty()) { "Please enter photo editing instructions." }

        val response = withTimeout(60_000L) {
            imageModel.generateContent(
                content {
                    image(inputBitmap)
                    text(cleanInstruction)
                }
            )
        }
        val imagePart = response.candidates.firstOrNull()
            ?.content?.parts?.filterIsInstance<ImagePart>()
            ?.firstOrNull()

        imagePart?.image
            ?: throw IllegalStateException("Gemini did not return an edited image. Try a clearer editing instruction or check Firebase Blaze quota.")
    }

    suspend fun saveBitmapToInternalStorage(context: Context, bitmap: Bitmap): String =
        withContext(Dispatchers.IO) {
            val dir = File(context.filesDir, "khizr_images").apply {
                if (!exists()) mkdirs()
            }
            val file = File(dir, "khizr_img_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file.absolutePath
        }

    suspend fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val decoded = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val width = info.size.width
                        val height = info.size.height
                        if (width > maxDim || height > maxDim) {
                            val scale = maxDim.toFloat() / maxOf(width, height).toFloat()
                            decoder.setTargetSize(
                                (width * scale).toInt().coerceAtLeast(1),
                                (height * scale).toInt().coerceAtLeast(1)
                            )
                        }
                        decoder.isMutableRequired = false
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }
                decoded
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to decode bitmap from Photo Picker URI", e)
                null
            }
        }
}
