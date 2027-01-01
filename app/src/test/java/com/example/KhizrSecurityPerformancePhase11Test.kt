package com.example

import com.example.data.ai.KhizrImageRepository
import com.example.data.remote.redactDiagnosticMessage
import com.example.live.KhizrLiveInteractionCoordinator
import com.example.ui.screens.isAllowedBuilderSandboxUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class KhizrSecurityPerformancePhase11Test {

    @Test
    fun builderSandboxUrlAllowlist_blocksHtmlDataJavascriptAndForeignBlobs() {
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/"))
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/assets/app.js"))
        assertTrue(isAllowedBuilderSandboxUrl("data:image/png;base64,iVBORw0KGgo="))
        assertTrue(isAllowedBuilderSandboxUrl("data:image/svg+xml;utf8,<svg></svg>"))
        assertTrue(isAllowedBuilderSandboxUrl("blob:https://khizr.local/session-1"))

        assertFalse(isAllowedBuilderSandboxUrl("data:text/html,<script>alert(1)</script>"))
        assertFalse(isAllowedBuilderSandboxUrl("data:application/xhtml+xml;base64,PHNjcmlwdD4="))
        assertFalse(isAllowedBuilderSandboxUrl("javascript:alert(1)"))
        assertFalse(isAllowedBuilderSandboxUrl("blob:https://attacker.example/uuid"))
        assertFalse(isAllowedBuilderSandboxUrl("https://khizr.local.attacker.example/"))
        assertFalse(isAllowedBuilderSandboxUrl("http://khizr.local/"))
        assertFalse(isAllowedBuilderSandboxUrl("file:///etc/passwd"))
    }

    @Test
    fun sanitizeSharedIntentText_trimsBlanksAndCapsOversizedPayloads() {
        assertNull(MainActivity.sanitizeSharedIntentText(null))
        assertNull(MainActivity.sanitizeSharedIntentText("   \n\t  "))
        assertEquals("Hello KHIZR", MainActivity.sanitizeSharedIntentText("  Hello KHIZR  "))

        val oversized = "a".repeat(MainActivity.MAX_SHARED_TEXT_CHARS + 500)
        val sanitized = MainActivity.sanitizeSharedIntentText(oversized)
        assertEquals(MainActivity.MAX_SHARED_TEXT_CHARS, sanitized?.length)
    }

    @Test
    fun imageRepository_calculateInSampleSize_downsamplesLargeBitmapsToPowerOfTwo() {
        assertEquals(1, KhizrImageRepository.calculateInSampleSize(0, 0, 1280))
        assertEquals(1, KhizrImageRepository.calculateInSampleSize(800, 600, 1280))
        assertEquals(2, KhizrImageRepository.calculateInSampleSize(2400, 1600, 1280))
        assertEquals(4, KhizrImageRepository.calculateInSampleSize(4032, 3024, 1280))
        assertEquals(8, KhizrImageRepository.calculateInSampleSize(8192, 4096, 1280))
    }

    @Test
    fun imageRepository_pruneOldCachedImages_keepsNewestUpToLimit() {
        val dir = createTempDirectory("khizr_img_prune_test").toFile()
        try {
            val files = (1..5).map { idx ->
                File(dir, "khizr_img_$idx.png").apply {
                    writeText("img$idx")
                    setLastModified(1_700_000_000_000L + idx * 1_000L)
                }
            }
            KhizrImageRepository.pruneOldCachedImages(dir, maxFiles = 3)
            val remaining = dir.listFiles()?.map { it.name }?.toSet().orEmpty()
            assertEquals(setOf("khizr_img_3.png", "khizr_img_4.png", "khizr_img_5.png"), remaining)
            assertFalse(files[0].exists())
            assertFalse(files[1].exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun redactDiagnosticMessage_masksEmailsAndLongTokensWhileKeepingContext() {
        val raw = "PERMISSION_DENIED for user.test@example.com token=abcdefghijklmnopqrstuvwxyz0123456789\n  retry"
        val redacted = redactDiagnosticMessage(raw)
        assertFalse(redacted.contains("user.test@example.com"))
        assertFalse(redacted.contains("abcdefghijklmnopqrstuvwxyz0123456789"))
        assertTrue(redacted.contains("PERMISSION_DENIED"))
        assertTrue(redacted.contains("<email>"))
        assertTrue(redacted.contains("<redacted>"))
        assertTrue(redacted.contains("retry"))
    }

    @Test
    fun liveInteractionCoordinator_appendBoundedRecentAction_capsMemoryAtLimit() {
        val list = mutableListOf<String>()
        repeat(45) { idx ->
            KhizrLiveInteractionCoordinator.appendBoundedRecentAction(list, "Action $idx")
        }
        assertEquals(KhizrLiveInteractionCoordinator.MAX_RECENT_COMPLETED_ACTIONS, list.size)
        assertEquals("Action 15", list.first())
        assertEquals("Action 44", list.last())
    }
}
