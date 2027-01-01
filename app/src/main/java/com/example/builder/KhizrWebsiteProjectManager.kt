package com.example.builder

import java.util.Locale

data class BuilderProjectFile(
    val path: String,
    val content: String,
    val role: String = "FRONTEND"
) {
    val displayName: String
        get() = path.substringAfterLast('/')

    val extension: String
        get() = path.substringAfterLast('.', "").lowercase(Locale.ROOT)

    val mimeType: String
        get() = when (extension) {
            "html", "htm" -> "text/html"
            "css" -> "text/css"
            "js", "mjs" -> "application/javascript"
            "json" -> "application/json"
            "md" -> "text/markdown"
            else -> "text/plain"
        }
}

data class WebsiteDeploymentCheck(
    val label: String,
    val passed: Boolean,
    val detail: String
)

data class WebsiteDeploymentReadiness(
    val checks: List<WebsiteDeploymentCheck>,
    val isReadyForExport: Boolean,
    val summaryLabel: String
)

/**
 * Pure-Kotlin multi-file website project manager for Phase 7 (AI Website Builder).
 * Handles safe path sanitization, splitting HTML into frontend files (index.html, styles.css, app.js),
 * assembling self-contained preview HTML for the offline sandboxed WebView, generating clean
 * Node.js backend scaffolds, and computing honest deployment readiness checklists.
 * Zero dynamic native code loading and zero unauthorized external deployment calls.
 */
object KhizrWebsiteProjectManager {

    private val STYLE_BLOCK_REGEX = Regex("(?is)<style\\b[^>]*>(.*?)</style\\s*>")
    private val SCRIPT_BLOCK_REGEX = Regex("(?is)<script\\b(?![^>]*\\bsrc\\s*=)[^>]*>(.*?)</script\\s*>")
    private val MULTI_FILE_BLOCK_REGEX = Regex("(?s)===FILE:\\s*([^=\\r\\n]+?)\\s*===\\s*(.*?)\\s*===END_FILE===")

    fun sanitizeFilePath(raw: String): String {
        val normalized = raw.trim()
            .replace('\\', '/')
            .replace(Regex("/+"), "/")
            .trimStart('/')
        if (normalized.isEmpty()) return ""
        val segments = normalized.split('/')
            .map { seg ->
                seg.trim()
                    .replace(Regex("[^A-Za-z0-9._-]"), "-")
                    .replace(Regex("-{2,}"), "-")
                    .replace(Regex("-+\\."), ".")
                    .trim('.', '-')
            }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
        return segments.joinToString("/").take(64)
    }

    fun inferRole(path: String): String {
        val lower = path.lowercase(Locale.ROOT)
        return when {
            lower.endsWith(".css") -> "STYLE"
            lower.endsWith("server.js") || lower.startsWith("api/") || lower.startsWith("backend/") -> "BACKEND"
            lower.endsWith(".js") || lower.endsWith(".mjs") -> "SCRIPT"
            lower.endsWith(".md") || lower.endsWith(".txt") -> "DOCS"
            else -> "FRONTEND"
        }
    }

    /**
     * Splits a single self-contained HTML document into clean editable frontend files
     * (`index.html`, `styles.css`, `app.js`) while preserving any existing backend/docs files.
     */
    fun splitSingleHtmlToProjectFiles(
        html: String,
        existingExtras: List<BuilderProjectFile> = emptyList()
    ): List<BuilderProjectFile> {
        val trimmed = html.trim()
        if (trimmed.isEmpty()) return existingExtras

        val styles = mutableListOf<String>()
        var updatedHtml = STYLE_BLOCK_REGEX.replace(trimmed) { match ->
            val css = match.groupValues[1].trim()
            if (css.isNotEmpty()) {
                styles.add(css)
                "<link rel=\"stylesheet\" href=\"styles.css\">"
            } else {
                match.value
            }
        }

        val scripts = mutableListOf<String>()
        updatedHtml = SCRIPT_BLOCK_REGEX.replace(updatedHtml) { match ->
            val js = match.groupValues[1].trim()
            if (js.isNotEmpty()) {
                scripts.add(js)
                "<script src=\"app.js\"></script>"
            } else {
                match.value
            }
        }

        // Deduplicate repeated link/script placeholders if multiple blocks existed
        if (styles.size > 1) {
            var seenCss = false
            updatedHtml = updatedHtml.replace(Regex.fromLiteral("<link rel=\"stylesheet\" href=\"styles.css\">")) {
                if (seenCss) "" else {
                    seenCss = true
                    it.value
                }
            }
        }
        if (scripts.size > 1) {
            var seenJs = false
            updatedHtml = updatedHtml.replace(Regex.fromLiteral("<script src=\"app.js\"></script>")) {
                if (seenJs) "" else {
                    seenJs = true
                    it.value
                }
            }
        }

        val files = mutableListOf<BuilderProjectFile>()
        files.add(BuilderProjectFile("index.html", updatedHtml, "FRONTEND"))
        if (styles.isNotEmpty()) {
            files.add(BuilderProjectFile("styles.css", styles.joinToString("\n\n"), "STYLE"))
        }
        if (scripts.isNotEmpty()) {
            files.add(BuilderProjectFile("app.js", scripts.joinToString("\n\n"), "SCRIPT"))
        }

        existingExtras
            .filter { it.role == "BACKEND" || it.role == "DOCS" }
            .forEach { extra ->
                if (files.none { it.path.equals(extra.path, ignoreCase = true) }) {
                    files.add(extra)
                }
            }
        return files
    }

    /**
     * Parses `===FILE: path=== ... ===END_FILE===` responses when multi-file output is returned.
     */
    fun parseMultiFileResponse(raw: String): List<BuilderProjectFile> {
        val matches = MULTI_FILE_BLOCK_REGEX.findAll(raw).toList()
        if (matches.isEmpty()) return emptyList()
        val out = mutableListOf<BuilderProjectFile>()
        for (m in matches) {
            val path = sanitizeFilePath(m.groupValues[1])
            val body = m.groupValues[2].trim()
            if (path.isNotEmpty() && body.isNotEmpty()) {
                out.add(BuilderProjectFile(path = path, content = body, role = inferRole(path)))
            }
        }
        return out
    }

    /**
     * Inlines local CSS and JS project files into `index.html` so multi-file website edits
     * render immediately inside the offline sandboxed WebView preview.
     */
    fun assemblePreviewHtml(files: List<BuilderProjectFile>): String {
        val indexFile = files.firstOrNull { it.path.equals("index.html", ignoreCase = true) }
            ?: files.firstOrNull { it.extension == "html" || it.extension == "htm" }
            ?: return ""

        var html = indexFile.content
        val inlinedCssPaths = mutableSetOf<String>()
        val inlinedJsPaths = mutableSetOf<String>()

        // Replace local stylesheet <link> tags with inline <style>
        val linkRegex = Regex("(?i)<link\\b[^>]*href\\s*=\\s*[\"']([^\"':]+\\.css)[\"'][^>]*>")
        html = linkRegex.replace(html) { match ->
            val target = sanitizeFilePath(match.groupValues[1])
            val file = files.firstOrNull { it.path.equals(target, ignoreCase = true) }
            if (file != null) {
                inlinedCssPaths.add(file.path.lowercase(Locale.ROOT))
                "<style>\n${file.content}\n</style>"
            } else {
                match.value
            }
        }

        // Replace local <script src="..."> tags with inline <script>
        val scriptSrcRegex = Regex("(?i)<script\\b[^>]*src\\s*=\\s*[\"']([^\"':]+\\.m?js)[\"'][^>]*>\\s*</script\\s*>")
        html = scriptSrcRegex.replace(html) { match ->
            val target = sanitizeFilePath(match.groupValues[1])
            val file = files.firstOrNull { it.path.equals(target, ignoreCase = true) }
            if (file != null) {
                inlinedJsPaths.add(file.path.lowercase(Locale.ROOT))
                "<script>\n${file.content}\n</script>"
            } else {
                match.value
            }
        }

        // Inject any unreferenced STYLE files before </head>
        val extraCss = files.filter {
            it.role == "STYLE" && it.path.lowercase(Locale.ROOT) !in inlinedCssPaths && it.content.isNotBlank()
        }
        if (extraCss.isNotEmpty()) {
            val cssBlock = extraCss.joinToString("\n") { "<style>\n${it.content}\n</style>" }
            html = if (html.contains("</head>", ignoreCase = true)) {
                html.replace(Regex("(?i)</head>"), "$cssBlock\n</head>")
            } else {
                "$cssBlock\n$html"
            }
        }

        // Inject any unreferenced frontend SCRIPT files (never server.js/backend!) before </body>
        val extraJs = files.filter {
            it.role == "SCRIPT" &&
                it.path.lowercase(Locale.ROOT) !in inlinedJsPaths &&
                it.content.isNotBlank()
        }
        if (extraJs.isNotEmpty()) {
            val jsBlock = extraJs.joinToString("\n") { "<script>\n${it.content}\n</script>" }
            html = if (html.contains("</body>", ignoreCase = true)) {
                html.replace(Regex("(?i)</body>"), "$jsBlock\n</body>")
            } else {
                "$html\n$jsBlock"
            }
        }

        return html
    }

    fun buildBackendScaffold(projectTitle: String): List<BuilderProjectFile> {
        val safeTitle = projectTitle.trim().ifBlank { "KHIZR Website" }
        val serverJs = """
            // Generated by KHIZR Website Builder (Node.js / Express backend scaffold)
            // Keep secrets in environment variables (.env) — never hardcode API keys.
            import express from 'express';
            import path from 'path';
            import { fileURLToPath } from 'url';

            const __dirname = path.dirname(fileURLToPath(import.meta.url));
            const app = express();
            const PORT = Number(process.env.PORT) || 3000;

            app.use(express.json({ limit: '1mb' }));
            app.use(express.static(__dirname));

            app.get('/api/health', (_req, res) => {
              res.json({ ok: true, service: '${safeTitle.replace("'", "")}' });
            });

            app.post('/api/contact', (req, res) => {
              const name = String(req.body?.name ?? '').trim().slice(0, 80);
              const message = String(req.body?.message ?? '').trim().slice(0, 1000);
              if (!name || !message) {
                return res.status(400).json({ error: 'Name and message are required.' });
              }
              return res.json({ ok: true, received: true });
            });

            app.listen(PORT, () => {
              console.log(`Server running on http://localhost:${'$'}{PORT}`);
            });
        """.trimIndent()

        val readme = """
            # $safeTitle

            ## Project Files
            - `index.html`, `styles.css`, `app.js` — Responsive frontend
            - `server.js` — Optional Express backend scaffold (`/api/health`, `/api/contact`)

            ## Authorized Deployment
            1. Export the files to your computer or repository.
            2. Configure any environment variables securely on your host (never in client HTML/JS).
            3. Static frontend hosts: Firebase Hosting, Netlify, Vercel, or Cloudflare Pages.
            4. Full-stack Node host: run `npm init -y && npm install express && node server.js`.
        """.trimIndent()

        return listOf(
            BuilderProjectFile("server.js", serverJs, "BACKEND"),
            BuilderProjectFile("README.md", readme, "DOCS")
        )
    }

    fun buildDeploymentReadiness(
        files: List<BuilderProjectFile>,
        validationErrors: List<String>,
        runtimeConsoleErrors: List<String>
    ): WebsiteDeploymentReadiness {
        val indexHtml = files.firstOrNull { it.path.equals("index.html", ignoreCase = true) }?.content.orEmpty()
        val hasIndex = indexHtml.isNotBlank()
        val hasViewport = indexHtml.contains("name=\"viewport\"", ignoreCase = true) ||
            indexHtml.contains("name='viewport'", ignoreCase = true)
        val hasExternalCdn = files.any { f ->
            f.extension == "html" &&
                Regex("(?i)<(?:script|link)[^>]+(?:src|href)\\s*=\\s*[\"']https?://").containsMatchIn(f.content)
        }
        val hasBackend = files.any { it.role == "BACKEND" }
        val noStaticErrors = validationErrors.isEmpty()
        val noRuntimeErrors = runtimeConsoleErrors.isEmpty()

        val checks = listOf(
            WebsiteDeploymentCheck(
                label = "Entry file (index.html)",
                passed = hasIndex,
                detail = if (hasIndex) "Present (${files.size} file(s) in project)" else "Add or generate index.html"
            ),
            WebsiteDeploymentCheck(
                label = "Mobile viewport tag",
                passed = hasViewport,
                detail = if (hasViewport) "Configured for responsive mobile scaling" else "Missing viewport meta tag"
            ),
            WebsiteDeploymentCheck(
                label = "Static validation",
                passed = noStaticErrors,
                detail = if (noStaticErrors) "0 blocking errors" else "${validationErrors.size} error(s) to fix before deploy"
            ),
            WebsiteDeploymentCheck(
                label = "Sandbox runtime check",
                passed = noRuntimeErrors,
                detail = if (noRuntimeErrors) "0 JS console errors recorded" else "${runtimeConsoleErrors.size} runtime JS error(s)"
            ),
            WebsiteDeploymentCheck(
                label = "Self-contained assets",
                passed = !hasExternalCdn,
                detail = if (!hasExternalCdn) "No blocked external CDN dependencies" else "Uses external CDN URLs"
            ),
            WebsiteDeploymentCheck(
                label = "Backend scaffold",
                passed = true,
                detail = if (hasBackend) "Includes server.js (ready for Node.js host)" else "Static frontend only (add + Backend if needed)"
            )
        )

        val ready = hasIndex && hasViewport && noStaticErrors && noRuntimeErrors
        return WebsiteDeploymentReadiness(
            checks = checks,
            isReadyForExport = ready,
            summaryLabel = if (ready) {
                "Ready for authorized export & hosting"
            } else {
                "Fix checks below before deploying"
            }
        )
    }

    fun exportProjectAsBundleText(
        projectTitle: String,
        files: List<BuilderProjectFile>
    ): String {
        val safeTitle = projectTitle.trim().ifBlank { "KHIZR Website Project" }
        return buildString {
            appendLine("# $safeTitle (${files.size} files)")
            appendLine("# Exported from KHIZR AI Website Builder")
            appendLine()
            for (file in files) {
                appendLine("===FILE: ${file.path}===")
                appendLine(file.content)
                appendLine("===END_FILE===")
                appendLine()
            }
        }.trimEnd()
    }
}
