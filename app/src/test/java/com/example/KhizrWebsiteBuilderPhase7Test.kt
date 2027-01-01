package com.example

import com.example.builder.BuilderProjectFile
import com.example.builder.KhizrWebsiteProjectManager
import com.example.model.BuilderStudioState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KhizrWebsiteBuilderPhase7Test {

    @Test
    fun `sanitizeFilePath blocks traversal and normalizes slashes and invalid characters`() {
        assertEquals("etc/passwd", KhizrWebsiteProjectManager.sanitizeFilePath("../../etc/passwd"))
        assertEquals("styles.css", KhizrWebsiteProjectManager.sanitizeFilePath("/styles.css"))
        assertEquals("api/routes.js", KhizrWebsiteProjectManager.sanitizeFilePath("api\\routes.js"))
        assertEquals("my-page.html", KhizrWebsiteProjectManager.sanitizeFilePath("my page?.html"))
        assertEquals("", KhizrWebsiteProjectManager.sanitizeFilePath("   /../../   "))
        val longName = "a".repeat(80) + ".js"
        assertTrue(KhizrWebsiteProjectManager.sanitizeFilePath(longName).length <= 64)
    }

    @Test
    fun `splitSingleHtmlToProjectFiles extracts style and inline script while preserving external script and extras`() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <meta name="viewport" content="width=device-width, initial-scale=1.0">
              <style>body { margin: 0; }</style>
              <style>h1 { color: teal; }</style>
              <script src="https://example.com/analytics.js"></script>
            </head>
            <body>
              <h1>Hello</h1>
              <script>const a = 1;</script>
              <script>console.log(a);</script>
            </body>
            </html>
        """.trimIndent()
        val extras = listOf(
            BuilderProjectFile("server.js", "console.log('server');", "BACKEND"),
            BuilderProjectFile("README.md", "# Docs", "DOCS")
        )

        val files = KhizrWebsiteProjectManager.splitSingleHtmlToProjectFiles(html, extras)
        val byPath = files.associateBy { it.path }

        assertEquals(listOf("index.html", "styles.css", "app.js", "server.js", "README.md"), files.map { it.path })
        val index = byPath.getValue("index.html").content
        assertTrue(index.contains("https://example.com/analytics.js"))
        assertEquals(1, Regex("""<link rel="stylesheet" href="styles\.css">""").findAll(index).count())
        assertEquals(1, Regex("""<script src="app\.js"></script>""").findAll(index).count())
        assertTrue(byPath.getValue("styles.css").content.contains("body { margin: 0; }"))
        assertTrue(byPath.getValue("styles.css").content.contains("h1 { color: teal; }"))
        assertTrue(byPath.getValue("app.js").content.contains("const a = 1;"))
        assertTrue(byPath.getValue("app.js").content.contains("console.log(a);"))
        assertEquals("BACKEND", byPath.getValue("server.js").role)
        assertEquals("DOCS", byPath.getValue("README.md").role)
    }

    @Test
    fun `assemblePreviewHtml inlines referenced and extra frontend assets but never backend code`() {
        val files = listOf(
            BuilderProjectFile(
                path = "index.html",
                content = """
                    <!DOCTYPE html>
                    <html>
                    <head>
                      <link rel="stylesheet" href="styles.css">
                    </head>
                    <body>
                      <div id="app"></div>
                      <script src="app.js"></script>
                    </body>
                    </html>
                """.trimIndent(),
                role = "FRONTEND"
            ),
            BuilderProjectFile("styles.css", "body { background: #111; }", "STYLE"),
            BuilderProjectFile("theme.css", ".accent { color: cyan; }", "STYLE"),
            BuilderProjectFile("app.js", "window.appReady = true;", "SCRIPT"),
            BuilderProjectFile("helpers.js", "function greet() { return 'hi'; }", "SCRIPT"),
            BuilderProjectFile("server.js", "const SECRET_SERVER_MARKER = true;", "BACKEND")
        )

        val preview = KhizrWebsiteProjectManager.assemblePreviewHtml(files)
        assertTrue(preview.contains("background: #111;"))
        assertTrue(preview.contains(".accent { color: cyan; }"))
        assertTrue(preview.contains("window.appReady = true;"))
        assertTrue(preview.contains("function greet()"))
        assertFalse(preview.contains("SECRET_SERVER_MARKER"))
        assertFalse(preview.contains("href=\"styles.css\""))
        assertFalse(preview.contains("src=\"app.js\""))
    }

    @Test
    fun `exportProjectAsBundleText and parseMultiFileResponse round-trip cleanly`() {
        val original = listOf(
            BuilderProjectFile("index.html", "<!DOCTYPE html><html><body>Hi</body></html>", "FRONTEND"),
            BuilderProjectFile("styles.css", "body { color: #222; }", "STYLE"),
            BuilderProjectFile("server.js", "import express from 'express';", "BACKEND")
        )

        val bundle = KhizrWebsiteProjectManager.exportProjectAsBundleText("Portfolio Site", original)
        assertTrue(bundle.contains("Portfolio Site (3 files)"))

        val parsed = KhizrWebsiteProjectManager.parseMultiFileResponse(bundle)
        assertEquals(3, parsed.size)
        assertEquals(original.map { it.path }, parsed.map { it.path })
        assertEquals(original.map { it.content }, parsed.map { it.content })
        assertEquals(listOf("FRONTEND", "STYLE", "BACKEND"), parsed.map { it.role })
    }

    @Test
    fun `buildBackendScaffold creates clean server and readme without hardcoded secrets`() {
        val scaffold = KhizrWebsiteProjectManager.buildBackendScaffold("KHIZR Demo")
        assertEquals(2, scaffold.size)
        val server = scaffold.first { it.path == "server.js" }
        val readme = scaffold.first { it.path == "README.md" }

        assertEquals("BACKEND", server.role)
        assertTrue(server.content.contains("process.env.PORT"))
        assertTrue(server.content.contains("/api/health"))
        assertTrue(server.content.contains("/api/contact"))
        assertFalse(server.content.contains("AIza"))
        assertFalse(server.content.contains("sk-"))

        assertEquals("DOCS", readme.role)
        assertTrue(readme.content.contains("KHIZR Demo"))
        assertTrue(readme.content.contains("Authorized Deployment"))
    }

    @Test
    fun `buildDeploymentReadiness reflects index, viewport, validation, runtime errors, and backend status`() {
        val cleanFiles = listOf(
            BuilderProjectFile(
                "index.html",
                "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\"></head><body>OK</body></html>",
                "FRONTEND"
            )
        )
        val ready = KhizrWebsiteProjectManager.buildDeploymentReadiness(
            files = cleanFiles,
            validationErrors = emptyList(),
            runtimeConsoleErrors = emptyList()
        )
        assertTrue(ready.isReadyForExport)
        assertTrue(ready.checks.all { it.passed })

        val brokenFiles = listOf(
            BuilderProjectFile(
                "index.html",
                "<html><head><script src=\"https://cdn.example.com/lib.js\"></script></head><body>Hi</body></html>",
                "FRONTEND"
            ),
            BuilderProjectFile("server.js", "console.log('hi');", "BACKEND")
        )
        val notReady = KhizrWebsiteProjectManager.buildDeploymentReadiness(
            files = brokenFiles,
            validationErrors = listOf("Missing doctype"),
            runtimeConsoleErrors = listOf("Uncaught ReferenceError: x")
        )
        assertFalse(notReady.isReadyForExport)
        val checksByLabel = notReady.checks.associateBy { it.label }
        assertFalse(checksByLabel.getValue("Mobile viewport tag").passed)
        assertFalse(checksByLabel.getValue("Static validation").passed)
        assertFalse(checksByLabel.getValue("Sandbox runtime check").passed)
        assertFalse(checksByLabel.getValue("Self-contained assets").passed)
        assertTrue(checksByLabel.getValue("Backend scaffold").detail.contains("server.js"))
    }

    @Test
    fun `BuilderStudioState preserves backward-compatible Phase 7 defaults`() {
        val state = BuilderStudioState()
        assertTrue(state.projectFiles.isEmpty())
        assertEquals("index.html", state.selectedFilePath)
        assertFalse(state.includeBackendScaffold)
        assertEquals("", state.previewHtmlOverride)
    }
}
