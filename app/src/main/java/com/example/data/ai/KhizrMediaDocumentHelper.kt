package com.example.data.ai

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

sealed interface KhizrPendingAttachment {
    data class Photo(
        val bitmap: Bitmap,
        val label: String = "Selected Photo"
    ) : KhizrPendingAttachment

    data class Video(
        val uri: Uri,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val durationMs: Long,
        val thumbnail: Bitmap?
    ) : KhizrPendingAttachment

    data class Document(
        val uri: Uri,
        val fileName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val isPdf: Boolean,
        val extractedText: String?,
        val previewSnippet: String
    ) : KhizrPendingAttachment
}

sealed interface AttachmentLoadResult {
    data class Success(val attachment: KhizrPendingAttachment) : AttachmentLoadResult
    data class Error(val message: String) : AttachmentLoadResult
}

/**
 * Zero-permission media & document loader backed by Android Photo Picker (`PickVisualMedia`)
 * and Storage Access Framework (`OpenDocument`).
 */
object KhizrMediaDocumentHelper {

    const val MAX_INLINE_BYTES: Long = 18L * 1024L * 1024L
    const val MAX_TEXT_CHARS: Int = 120_000

    private val textExtensions = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml",
        "html", "htm", "css", "js", "ts", "kt", "java", "py",
        "yaml", "yml", "log", "rtf", "sql", "gradle", "kts"
    )

    suspend fun loadVideoFromUri(context: Context, uri: Uri): AttachmentLoadResult =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val (rawName, queriedSize) = queryDisplayNameAndSize(context, uri)
                val fileName = rawName?.ifBlank { null } ?: "selected_video.mp4"
                val mimeType = resolver.getType(uri)?.takeIf { it.startsWith("video/") } ?: "video/mp4"

                if (queriedSize > MAX_INLINE_BYTES) {
                    return@withContext AttachmentLoadResult.Error(
                        "Video is ${formatFileSize(queriedSize)}. Please select a clip under 18 MB for direct AI analysis."
                    )
                }

                var durationMs = 0L
                var thumbnail: Bitmap? = null
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?.coerceAtLeast(0L)
                        ?: 0L
                    thumbnail = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    // Metadata/thumbnail extraction is best-effort; bytes are still readable cleanly.
                } finally {
                    runCatching { retriever.release() }
                }

                val measuredSize = if (queriedSize > 0L) {
                    queriedSize
                } else {
                    measureBoundedSize(context, uri, MAX_INLINE_BYTES)
                }
                if (measuredSize < 0L || measuredSize > MAX_INLINE_BYTES) {
                    return@withContext AttachmentLoadResult.Error(
                        "Video exceeds the 18 MB inline AI analysis limit. Try a shorter or smaller clip."
                    )
                }

                AttachmentLoadResult.Success(
                    KhizrPendingAttachment.Video(
                        uri = uri,
                        fileName = fileName,
                        mimeType = mimeType,
                        sizeBytes = measuredSize,
                        durationMs = durationMs,
                        thumbnail = thumbnail
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AttachmentLoadResult.Error(
                    e.localizedMessage ?: "Unable to open the selected video."
                )
            }
        }

    suspend fun loadDocumentFromUri(context: Context, uri: Uri): AttachmentLoadResult =
        withContext(Dispatchers.IO) {
            try {
                val resolver = context.contentResolver
                val (rawName, queriedSize) = queryDisplayNameAndSize(context, uri)
                val fileName = rawName?.ifBlank { null } ?: "document"
                val mimeType = resolver.getType(uri) ?: inferMimeTypeFromName(fileName)

                if (isPdfDocument(fileName, mimeType)) {
                    val measuredSize = if (queriedSize > 0L) {
                        queriedSize
                    } else {
                        measureBoundedSize(context, uri, MAX_INLINE_BYTES)
                    }
                    if (measuredSize < 0L || measuredSize > MAX_INLINE_BYTES) {
                        return@withContext AttachmentLoadResult.Error(
                            "PDF exceeds the 18 MB limit (${if (measuredSize > 0) formatFileSize(measuredSize) else "oversized"}). Please pick a smaller PDF."
                        )
                    }
                    return@withContext AttachmentLoadResult.Success(
                        KhizrPendingAttachment.Document(
                            uri = uri,
                            fileName = fileName,
                            mimeType = "application/pdf",
                            sizeBytes = measuredSize,
                            isPdf = true,
                            extractedText = null,
                            previewSnippet = "PDF document (${formatFileSize(measuredSize)}) ready for AI reading & Q&A"
                        )
                    )
                }

                if (isSupportedTextDocument(fileName, mimeType)) {
                    val rawBytes = readBoundedBytes(context, uri, MAX_INLINE_BYTES)
                        ?: return@withContext AttachmentLoadResult.Error(
                            "Document is too large (max 18 MB) or unreadable."
                        )
                    val decoded = rawBytes.toString(Charsets.UTF_8)
                    val trimmedText = if (decoded.length > MAX_TEXT_CHARS) {
                        decoded.take(MAX_TEXT_CHARS) + "\n\n[Truncated after $MAX_TEXT_CHARS characters]"
                    } else {
                        decoded
                    }
                    val snippet = trimmedText
                        .lineSequence()
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .take(2)
                        .joinToString(" • ")
                        .take(120)
                        .ifBlank { "Text document (${formatFileSize(rawBytes.size.toLong())})" }

                    return@withContext AttachmentLoadResult.Success(
                        KhizrPendingAttachment.Document(
                            uri = uri,
                            fileName = fileName,
                            mimeType = mimeType,
                            sizeBytes = rawBytes.size.toLong(),
                            isPdf = false,
                            extractedText = trimmedText,
                            previewSnippet = snippet
                        )
                    )
                }

                AttachmentLoadResult.Error(
                    "Unsupported file type ($mimeType). Please pick a PDF, TXT, Markdown, CSV, JSON, XML, or HTML document."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                AttachmentLoadResult.Error(
                    e.localizedMessage ?: "Unable to read the selected document."
                )
            }
        }

    suspend fun readBoundedBytes(
        context: Context,
        uri: Uri,
        maxBytes: Long = MAX_INLINE_BYTES
    ): ByteArray? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return@withContext null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun measureBoundedSize(context: Context, uri: Uri, maxBytes: Long): Long {
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val buffer = ByteArray(16_384)
                var total = 0L
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) return -1L
                }
                total
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String?, Long> {
        var name: String? = null
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        }
        return name to size
    }

    fun isPdfDocument(fileName: String, mimeType: String?): Boolean {
        val normalizedMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        return normalizedMime == "application/pdf" ||
            fileName.lowercase(Locale.ROOT).endsWith(".pdf")
    }

    fun isSupportedTextDocument(fileName: String, mimeType: String?): Boolean {
        val normalizedMime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        if (normalizedMime.startsWith("text/") ||
            normalizedMime == "application/json" ||
            normalizedMime == "application/xml" ||
            normalizedMime == "application/xhtml+xml" ||
            normalizedMime == "application/rtf"
        ) {
            return true
        }
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return ext in textExtensions
    }

    private fun inferMimeTypeFromName(fileName: String): String {
        return when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "pdf" -> "application/pdf"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "html", "htm" -> "text/html"
            "csv" -> "text/csv"
            "md", "markdown" -> "text/markdown"
            else -> "text/plain"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDurationMs(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSecs = durationMs / 1000L
        val mins = totalSecs / 60L
        val secs = totalSecs % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }

    fun stripMarkdownCodeFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        val withoutOpening = if (firstNewline >= 0) {
            trimmed.substring(firstNewline + 1)
        } else {
            trimmed.removePrefix("```")
        }
        val closingIdx = withoutOpening.lastIndexOf("```")
        val cleaned = if (closingIdx >= 0) {
            withoutOpening.substring(0, closingIdx)
        } else {
            withoutOpening
        }
        return cleaned.trim()
    }
}
