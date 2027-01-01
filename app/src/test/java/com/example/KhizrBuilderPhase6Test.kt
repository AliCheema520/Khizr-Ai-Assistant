package com.example

import com.example.builder.KhizrBuilderValidator
import com.example.model.BuilderStudioState
import com.example.model.BuilderTargetType
import com.example.ui.screens.isAllowedBuilderSandboxUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrBuilderPhase6Test {

    @Test
    fun `valid Kotlin Compose code passes static validation and ignores braces in strings and comments`() {
        val validKotlin = """
            package com.example.generated

            import androidx.compose.material3.Text
            import androidx.compose.runtime.Composable

            // Comment with stray { brace
            @Composable
            fun GreetingScreen() {
                val sample = "curly { and ) inside string"
                Text(text = sample)
            }
        """.trimIndent()

        val report = KhizrBuilderValidator.validate(BuilderTargetType.ANDROID_APP, validKotlin)
        assertTrue(report.isPassing)
        assertEquals(0, report.errorCount)
        assertEquals(0, report.warningCount)
        assertTrue(report.summaryLabel.startsWith("Checks passed"))
    }

    @Test
    fun `broken Kotlin Compose reports delimiter, safety, secret, legacy view, and stub issues`() {
        val fakeKey = "AIza" + "Sy" + "0123456789abcdefghijklmnopqrstuvwxyz"
        val badKotlin = """
            fun BrokenScreen() {
                val key = "$fakeKey"
                val loader = DexClassLoader("/data/foo.dex", null, null, null)
                setContentView(0)
                TODO("finish later")
        """.trimIndent()

        val report = KhizrBuilderValidator.validate(BuilderTargetType.ANDROID_APP, badKotlin)
        assertFalse(report.isPassing)
        val rules = report.diagnostics.map { it.rule }.toSet()
        assertTrue(rules.contains("hardcoded_secret"))
        assertTrue(rules.contains("unsafe_android_api"))
        assertTrue(rules.contains("legacy_view_api"))
        assertTrue(rules.contains("incomplete_stub"))
        assertTrue(rules.contains("missing_package"))
        assertTrue(rules.contains("missing_imports"))
        assertTrue(rules.contains("missing_composable"))
        assertTrue(rules.contains("unclosed_delimiter"))
    }

    @Test
    fun `valid HTML5 website and game pass validation cleanly`() {
        val validGame = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <style>body { margin: 0; }</style>
            </head>
            <body>
              <canvas id="c"></canvas>
              <script>
                const canvas = document.getElementById('c');
                canvas.addEventListener('pointerdown', () => {
                  const text = "brace } inside string";
                  console.log(text);
                });
              </script>
            </body>
            </html>
        """.trimIndent()

        val report = KhizrBuilderValidator.validate(BuilderTargetType.GAME, validGame)
        assertTrue(report.isPassing)
        assertEquals(0, report.errorCount)
        assertEquals(0, report.warningCount)
    }

    @Test
    fun `broken HTML game flags truncation, script syntax errors, external CDN, and missing controls`() {
        val badGame = """
            <html>
            <head>
              <script src="https://cdn.example.com/lib.js"></script>
              <style>body { color: white; }
            </head>
            <body>
              <script>
                function loop() {
                  if (true) {
                    console.log('oops');
              </script>
        """.trimIndent()

        val report = KhizrBuilderValidator.validate(BuilderTargetType.GAME, badGame)
        assertFalse(report.isPassing)
        val rules = report.diagnostics.map { it.rule }.toSet()
        assertTrue(rules.contains("missing_doctype"))
        assertTrue(rules.contains("unclosed_html"))
        assertTrue(rules.contains("unbalanced_style_tag"))
        assertTrue(rules.contains("external_cdn"))
        assertTrue(rules.contains("unclosed_delimiter"))
        assertTrue(rules.contains("missing_viewport"))
        assertTrue(rules.contains("missing_game_controls"))
    }

    @Test
    fun `fix prompt formatter includes static and runtime JS console errors and preserves sandbox guard`() {
        val emptyReport = KhizrBuilderValidator.validate(BuilderTargetType.WEBSITE, "")
        val promptWithRuntime = KhizrBuilderValidator.formatDiagnosticsForFixPrompt(
            report = emptyReport,
            runtimeConsoleErrors = listOf("Line 14: Uncaught ReferenceError: score is not defined")
        )
        assertTrue(promptWithRuntime.contains("Static validation findings"))
        assertTrue(promptWithRuntime.contains("Runtime WebView console errors"))
        assertTrue(promptWithRuntime.contains("ReferenceError"))

        val cleanKotlin = """
            package com.example.generated
            import androidx.compose.runtime.Composable
            @Composable
            fun OkScreen() {}
        """.trimIndent()
        val cleanReport = KhizrBuilderValidator.validate(BuilderTargetType.ANDROID_APP, cleanKotlin)
        val fallbackPrompt = KhizrBuilderValidator.formatDiagnosticsForFixPrompt(cleanReport)
        assertTrue(fallbackPrompt.contains("subtle bugs", ignoreCase = true))

        val state = BuilderStudioState()
        assertFalse(state.isEditingCode)
        assertTrue(state.revisionHistory.isEmpty())
        assertTrue(isAllowedBuilderSandboxUrl("https://khizr.local/index.html"))
        assertFalse(isAllowedBuilderSandboxUrl("https://evil.example.com/script.js"))
    }
}
