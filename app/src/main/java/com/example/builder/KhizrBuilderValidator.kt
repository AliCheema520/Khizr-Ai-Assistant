package com.example.builder

import com.example.model.BuilderTargetType

enum class BuilderIssueSeverity {
    ERROR,
    WARNING
}

data class BuilderDiagnostic(
    val severity: BuilderIssueSeverity,
    val line: Int?,
    val message: String,
    val rule: String
) {
    fun formatLine(): String {
        val prefix = if (severity == BuilderIssueSeverity.ERROR) "Error" else "Warning"
        return if (line != null && line > 0) "$prefix (line $line): $message" else "$prefix: $message"
    }
}

data class BuilderValidationReport(
    val targetType: BuilderTargetType,
    val diagnostics: List<BuilderDiagnostic>,
    val lineCount: Int,
    val charCount: Int
) {
    val errors: List<BuilderDiagnostic>
        get() = diagnostics.filter { it.severity == BuilderIssueSeverity.ERROR }

    val warnings: List<BuilderDiagnostic>
        get() = diagnostics.filter { it.severity == BuilderIssueSeverity.WARNING }

    val errorCount: Int get() = errors.size
    val warningCount: Int get() = warnings.size
    val isPassing: Boolean get() = errorCount == 0

    val summaryLabel: String
        get() = when {
            errorCount > 0 -> "$errorCount error(s), $warningCount warning(s)"
            warningCount > 0 -> "Passed with $warningCount warning(s)"
            else -> "Checks passed ($lineCount lines)"
        }
}

/**
 * Pure-Kotlin static validator & AI revision prompt builder for KHIZR Builder Studio.
 * Performs real syntax/structure/safety checks without executing dynamic native code (Play-safe).
 */
object KhizrBuilderValidator {

    private val HARDCODED_SECRET_PATTERNS = listOf(
        Regex("AIza[0-9A-Za-z_-]{35}") to "Hardcoded Google API key detected.",
        Regex("sk-[A-Za-z0-9]{20,}") to "Hardcoded API secret key detected.",
        Regex("-----BEGIN (?:RSA |EC )?PRIVATE KEY-----") to "Embedded private key detected."
    )

    private val UNSAFE_ANDROID_PATTERNS = listOf(
        Regex("\\b(DexClassLoader|PathClassLoader|InMemoryDexClassLoader)\\b") to
            "Dynamic code loading API detected (restricted by Google Play policy).",
        Regex("Runtime\\.getRuntime\\(\\)\\.exec\\s*\\(") to
            "Shell command execution detected (unsafe for generated Android code)."
    )

    private val EXTERNAL_ASSET_TAG_REGEX = Regex(
        "(?i)<(?:script|link)[^>]+(?:src|href)\\s*=\\s*[\"']https?://[^\"']+[\"'][^>]*>"
    )

    fun validate(targetType: BuilderTargetType, code: String): BuilderValidationReport {
        val trimmed = code.trim()
        val lineCount = if (trimmed.isEmpty()) 0 else code.lines().size
        val charCount = code.length
        val issues = mutableListOf<BuilderDiagnostic>()

        if (trimmed.isEmpty()) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.ERROR,
                    line = null,
                    message = "Generated code is empty.",
                    rule = "empty_output"
                )
            )
            return BuilderValidationReport(targetType, issues, 0, 0)
        }

        // Common hardcoded secret check across all targets
        for ((pattern, msg) in HARDCODED_SECRET_PATTERNS) {
            val match = pattern.find(code)
            if (match != null) {
                issues.add(
                    BuilderDiagnostic(
                        severity = BuilderIssueSeverity.ERROR,
                        line = lineNumberOfOffset(code, match.range.first),
                        message = msg,
                        rule = "hardcoded_secret"
                    )
                )
            }
        }

        when (targetType) {
            BuilderTargetType.ANDROID_APP -> validateKotlinCompose(code, issues)
            BuilderTargetType.WEBSITE -> validateHtml(code, isGame = false, issues = issues)
            BuilderTargetType.GAME -> validateHtml(code, isGame = true, issues = issues)
        }

        return BuilderValidationReport(targetType, issues, lineCount, charCount)
    }

    private fun validateKotlinCompose(code: String, issues: MutableList<BuilderDiagnostic>) {
        if (!Regex("(?m)^\\s*package\\s+[A-Za-z0-9_.]+").containsMatchIn(code)) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = 1,
                    message = "Missing package declaration (e.g., package com.example.generated).",
                    rule = "missing_package"
                )
            )
        }
        if (!Regex("(?m)^\\s*import\\s+[A-Za-z0-9_.*]+").containsMatchIn(code)) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = 1,
                    message = "Missing import statements; Android Studio may show unresolved symbols.",
                    rule = "missing_imports"
                )
            )
        }
        if (!code.contains("@Composable")) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = null,
                    message = "No @Composable function found.",
                    rule = "missing_composable"
                )
            )
        }

        if (code.contains("setContentView(") || code.contains("findViewById(")) {
            val idx = listOf(code.indexOf("setContentView("), code.indexOf("findViewById("))
                .filter { it >= 0 }.minOrNull()
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = idx?.let { lineNumberOfOffset(code, it) },
                    message = "Legacy View/XML API detected; prefer pure Jetpack Compose.",
                    rule = "legacy_view_api"
                )
            )
        }

        for ((pattern, msg) in UNSAFE_ANDROID_PATTERNS) {
            val match = pattern.find(code)
            if (match != null) {
                issues.add(
                    BuilderDiagnostic(
                        severity = BuilderIssueSeverity.ERROR,
                        line = lineNumberOfOffset(code, match.range.first),
                        message = msg,
                        rule = "unsafe_android_api"
                    )
                )
            }
        }

        val todoMatch = Regex("\\b(TODO\\(|NotImplementedError\\b)").find(code)
        if (todoMatch != null) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = lineNumberOfOffset(code, todoMatch.range.first),
                    message = "Contains unimplemented TODO() or NotImplementedError stub.",
                    rule = "incomplete_stub"
                )
            )
        }

        checkBalancedDelimiters(code, isKotlin = true, issues = issues, lineOffset = 0)
    }

    private fun validateHtml(code: String, isGame: Boolean, issues: MutableList<BuilderDiagnostic>) {
        val lower = code.lowercase()
        if (!lower.contains("<!doctype html")) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = 1,
                    message = "Missing <!DOCTYPE html> declaration.",
                    rule = "missing_doctype"
                )
            )
        }
        if (!lower.contains("</html>")) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.ERROR,
                    line = code.lines().size,
                    message = "Missing closing </html> tag (output may be incomplete or truncated).",
                    rule = "unclosed_html"
                )
            )
        }

        val openScripts = Regex("(?i)<script\\b[^>]*>").findAll(code).count()
        val closeScripts = Regex("(?i)</script\\s*>").findAll(code).count()
        if (openScripts != closeScripts) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.ERROR,
                    line = null,
                    message = "Unbalanced <script> tags ($openScripts opened, $closeScripts closed).",
                    rule = "unbalanced_script_tag"
                )
            )
        }

        val openStyles = Regex("(?i)<style\\b[^>]*>").findAll(code).count()
        val closeStyles = Regex("(?i)</style\\s*>").findAll(code).count()
        if (openStyles != closeStyles) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.ERROR,
                    line = null,
                    message = "Unbalanced <style> tags ($openStyles opened, $closeStyles closed).",
                    rule = "unbalanced_style_tag"
                )
            )
        }

        // Validate JS delimiter balance inside inline <script> blocks
        val scriptBlockRegex = Regex("(?is)<script\\b[^>]*>(.*?)</script\\s*>")
        for (match in scriptBlockRegex.findAll(code)) {
            val bodyGroup = match.groups[1] ?: continue
            val scriptBody = bodyGroup.value
            if (scriptBody.isNotBlank()) {
                val startLineOffset = lineNumberOfOffset(code, bodyGroup.range.first) - 1
                checkBalancedDelimiters(
                    code = scriptBody,
                    isKotlin = false,
                    issues = issues,
                    lineOffset = startLineOffset
                )
            }
        }

        val externalMatch = EXTERNAL_ASSET_TAG_REGEX.find(code)
        if (externalMatch != null) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.WARNING,
                    line = lineNumberOfOffset(code, externalMatch.range.first),
                    message = "External CDN script/stylesheet detected; KHIZR's offline sandbox blocks external URLs.",
                    rule = "external_cdn"
                )
            )
        }

        if (isGame) {
            if (!lower.contains("name=\"viewport\"") && !lower.contains("name='viewport'")) {
                issues.add(
                    BuilderDiagnostic(
                        severity = BuilderIssueSeverity.WARNING,
                        line = 1,
                        message = "Missing viewport meta tag for mobile scaling.",
                        rule = "missing_viewport"
                    )
                )
            }
            val hasInteraction = listOf("touchstart", "pointerdown", "click", "mousedown", "keydown")
                .any { lower.contains(it) }
            if (!hasInteraction) {
                issues.add(
                    BuilderDiagnostic(
                        severity = BuilderIssueSeverity.WARNING,
                        line = null,
                        message = "No touch, pointer, click, or keyboard input handler detected.",
                        rule = "missing_game_controls"
                    )
                )
            }
        }
    }

    private fun checkBalancedDelimiters(
        code: String,
        isKotlin: Boolean,
        issues: MutableList<BuilderDiagnostic>,
        lineOffset: Int
    ) {
        data class OpenToken(val ch: Char, val line: Int)
        val stack = ArrayDeque<OpenToken>()
        var line = 1
        var i = 0
        var inLineComment = false
        var inBlockComment = false
        var inDoubleString = false
        var inSingleString = false
        var inBacktickString = false
        var inTripleQuote = false

        while (i < code.length) {
            val ch = code[i]
            val next = code.getOrNull(i + 1)

            if (ch == '\n') {
                line++
                inLineComment = false
                i++
                continue
            }

            if (inLineComment) {
                i++
                continue
            }
            if (inBlockComment) {
                if (ch == '*' && next == '/') {
                    inBlockComment = false
                    i += 2
                    continue
                }
                i++
                continue
            }
            if (inTripleQuote) {
                if (ch == '"' && next == '"' && code.getOrNull(i + 2) == '"') {
                    inTripleQuote = false
                    i += 3
                    continue
                }
                i++
                continue
            }
            if (inDoubleString) {
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == '"') inDoubleString = false
                i++
                continue
            }
            if (inSingleString) {
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == '\'') inSingleString = false
                i++
                continue
            }
            if (inBacktickString) {
                if (ch == '\\') {
                    i += 2
                    continue
                }
                if (ch == '`') inBacktickString = false
                i++
                continue
            }

            if (ch == '/' && next == '/') {
                inLineComment = true
                i += 2
                continue
            }
            if (ch == '/' && next == '*') {
                inBlockComment = true
                i += 2
                continue
            }
            if (isKotlin && ch == '"' && next == '"' && code.getOrNull(i + 2) == '"') {
                inTripleQuote = true
                i += 3
                continue
            }
            if (ch == '"') {
                inDoubleString = true
                i++
                continue
            }
            if (ch == '\'') {
                inSingleString = true
                i++
                continue
            }
            if (!isKotlin && ch == '`') {
                inBacktickString = true
                i++
                continue
            }

            when (ch) {
                '{', '(', '[' -> stack.addLast(OpenToken(ch, line))
                '}', ')', ']' -> {
                    val expected = when (ch) {
                        '}' -> '{'
                        ')' -> '('
                        else -> '['
                    }
                    val last = stack.lastOrNull()
                    if (last == null || last.ch != expected) {
                        issues.add(
                            BuilderDiagnostic(
                                severity = BuilderIssueSeverity.ERROR,
                                line = lineOffset + line,
                                message = "Unexpected closing '$ch'" + (last?.let { " (expected match for '${it.ch}' from line ${lineOffset + it.line})" } ?: ""),
                                rule = "unbalanced_delimiter"
                            )
                        )
                        return
                    }
                    stack.removeLast()
                }
            }
            i++
        }

        val unclosed = stack.lastOrNull()
        if (unclosed != null) {
            issues.add(
                BuilderDiagnostic(
                    severity = BuilderIssueSeverity.ERROR,
                    line = lineOffset + unclosed.line,
                    message = "Unclosed '${unclosed.ch}' delimiter.",
                    rule = "unclosed_delimiter"
                )
            )
        }
    }

    fun formatDiagnosticsForFixPrompt(
        report: BuilderValidationReport,
        runtimeConsoleErrors: List<String> = emptyList()
    ): String {
        val lines = mutableListOf<String>()
        if (report.errors.isNotEmpty() || report.warnings.isNotEmpty()) {
            lines.add("Static validation findings:")
            report.diagnostics.take(12).forEach { lines.add("- ${it.formatLine()}") }
        }
        if (runtimeConsoleErrors.isNotEmpty()) {
            lines.add("Runtime WebView console errors:")
            runtimeConsoleErrors.take(8).forEach { lines.add("- $it") }
        }
        if (lines.isEmpty()) {
            return "Inspect the code for subtle bugs, broken interactions, or mobile layout issues and return a cleaner fixed version."
        }
        return lines.joinToString("\n")
    }

    private fun lineNumberOfOffset(text: String, offset: Int): Int {
        if (offset <= 0) return 1
        val end = offset.coerceAtMost(text.length)
        var line = 1
        for (i in 0 until end) {
            if (text[i] == '\n') line++
        }
        return line
    }
}
