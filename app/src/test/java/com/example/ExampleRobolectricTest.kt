package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.ai.KhizrAiRepository
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Khizr`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Khizr", appName)
    }

    @Test
    fun `parseTranscriptionJson handles valid json, empty transcript diagnostics, and null fields`() {
        val repo = KhizrAiRepository()

        val normal = repo.parseTranscriptionJson(
            """{"transcript":"Assalam-o-Alaikum","detectedLanguage":"Roman Urdu","diagnosticReason":""}"""
        )
        assertEquals("Assalam-o-Alaikum", normal.transcript)
        assertEquals("Roman Urdu", normal.detectedLanguage)
        assertEquals("", normal.diagnosticReason)

        val silent = repo.parseTranscriptionJson(
            """{"transcript":null,"detectedLanguage":null,"diagnosticReason":"Only background static heard"}"""
        )
        assertEquals("", silent.transcript)
        assertEquals("Only background static heard", silent.diagnosticReason)

        val fenced = repo.parseTranscriptionJson(
            "```json\n{\"transcript\":\"Hello Khizr\",\"detectedLanguage\":\"English\",\"diagnosticReason\":\"\"}\n```"
        )
        assertEquals("Hello Khizr", fenced.transcript)
        assertEquals("English", fenced.detectedLanguage)
    }
}
