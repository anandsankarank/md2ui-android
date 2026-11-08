package com.amdui.parser

/**
 * RFC §5.4 Diagnostic linter for unclosed fences (`:::`, `???`, `|||`, `^^^`, `~~~`, `!!!`, `$$$`, `%%%`, ```` ``` ````).
 */
data class MarkdownParserDiagnostic(
    val line: Int,
    val fence: String,
    val message: String,
    val severity: Severity = Severity.WARNING
) {
    enum class Severity { INFO, WARNING, ERROR }
}

object MarkdownFenceLinter {
    private data class OpenFence(val fence: String, val line: Int)

    fun lint(markdown: String): List<MarkdownParserDiagnostic> {
        val diagnostics = mutableListOf<MarkdownParserDiagnostic>()
        val lines = markdown.lines()
        val stack = mutableListOf<OpenFence>()
        var inCodeFence = false
        var codeFenceLine = 0

        for (i in lines.indices) {
            val lineNo = i + 1
            val trimmed = lines[i].trim()
            if (trimmed.startsWith("```")) {
                if (inCodeFence) {
                    inCodeFence = false
                } else {
                    inCodeFence = true
                    codeFenceLine = lineNo
                }
                continue
            }
            if (inCodeFence) continue

            val fences = listOf(":::", "???", "|||", "^^^", "~~~", "!!!", "$$$", "%%%")
            for (f in fences) {
                if (trimmed == f) {
                    val lastIdx = stack.indexOfLast { it.fence == f }
                    if (lastIdx != -1) {
                        stack.removeAt(lastIdx)
                    }
                    break
                } else if (trimmed.startsWith(f)) {
                    // Single-line group `::: card Title | Body` or `||| else` / `||| case` / `^^^ Item` inside open block
                    if (f == "|||" && (trimmed.startsWith("||| else") || trimmed.startsWith("||| case") || trimmed.startsWith("||| default"))) {
                        break
                    }
                    if (f == "^^^" && stack.any { it.fence == "^^^" }) {
                        break
                    }
                    if (f == ":::" && trimmed.contains("|")) {
                        break
                    }
                    stack.add(OpenFence(f, lineNo))
                    break
                }
            }
        }

        if (inCodeFence) {
            diagnostics.add(
                MarkdownParserDiagnostic(
                    line = codeFenceLine,
                    fence = "```",
                    message = "Unclosed code block fence '```' opened at line $codeFenceLine"
                )
            )
        }

        for (open in stack) {
            diagnostics.add(
                MarkdownParserDiagnostic(
                    line = open.line,
                    fence = open.fence,
                    message = "Unclosed block fence '${open.fence}' opened at line ${open.line}"
                )
            )
        }

        return diagnostics
    }
}

