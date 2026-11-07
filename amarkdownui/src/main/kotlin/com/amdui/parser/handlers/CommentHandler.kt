package com.amdui.parser.handlers

import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Handles single-line HTML comments (<!-- ... -->), multi-line block comments,
 * and single-line developer comments (//).
 * Priority: 0 (checked before all other handlers).
 */
class CommentHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 0

    private var inBlockComment = false

    override fun reset() {
        inBlockComment = false
    }

    override fun finalize(context: MarkdownParserContext) {
        inBlockComment = false
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (inBlockComment) return true
        if (trimmed.startsWith("<!--")) return true
        if (trimmed.startsWith("//") && !trimmed.startsWith("///")) return true
        return false
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (inBlockComment) {
            val closeIdx = trimmed.indexOf("-->")
            if (closeIdx != -1) {
                inBlockComment = false
                val remaining = trimmed.substring(closeIdx + 3).trim()
                if (remaining.isNotEmpty()) {
                    context.processLine(remaining)
                }
            }
            return
        }

        if (trimmed.startsWith("<!--")) {
            val closeIdx = trimmed.indexOf("-->")
            if (closeIdx != -1) {
                // Self-contained on one line: <!-- comment --> [trailing content]
                val remaining = trimmed.substring(closeIdx + 3).trim()
                if (remaining.isNotEmpty()) {
                    context.processLine(remaining)
                }
                return
            } else {
                inBlockComment = true
                return
            }
        }

        if (trimmed.startsWith("//") && !trimmed.startsWith("///")) {
            return
        }
    }
}
