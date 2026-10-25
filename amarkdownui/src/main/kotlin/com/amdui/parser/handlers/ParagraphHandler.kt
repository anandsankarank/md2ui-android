package com.amdui.parser.handlers

import com.amdui.parser.MarkdownImplicitCloseHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Catch-all paragraph handler (Priority 20).
 * Accumulates consecutive non-blank lines into a single paragraph block.
 * Handles trailing double spaces (`  `) or trailing backslash (`\`) as soft/hard breaks.
 */
class ParagraphHandler : MarkdownLineHandler, MarkdownImplicitCloseHandler {
    override val priority: Int = 20

    private data class PendingLine(val text: String, val hasSoftBreak: Boolean)
    private val pending = mutableListOf<PendingLine>()

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        // Catch-all line handler
        return true
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        // Close every other implicit block (e.g. list, table) except ourselves
        context.closeImplicitBlocks(excluding = this)

        val stripped = line.trimStart(' ', '\t')
        val (content, hasSoftBreak) = detectSoftBreak(stripped)
        pending.add(PendingLine(content, hasSoftBreak))
    }

    override fun close(context: MarkdownParserContext) {
        flush(context)
    }

    private fun flush(context: MarkdownParserContext) {
        if (pending.isEmpty()) return

        val builder = StringBuilder()
        for (i in pending.indices) {
            val entry = pending[i]
            builder.append(entry.text)
            if (i < pending.size - 1) {
                if (entry.hasSoftBreak) {
                    builder.append("\n")
                } else {
                    builder.append(" ")
                }
            }
        }

        val text = builder.toString().trim()
        if (text.isNotEmpty()) {
            context.characters(text)
        }
        pending.clear()
    }

    private fun detectSoftBreak(line: String): Pair<String, Boolean> {
        if (line.endsWith("  ")) {
            var content = line
            while (content.endsWith(" ")) {
                content = content.substring(0, content.length - 1)
            }
            return Pair(content, true)
        }
        if (line.endsWith("\\")) {
            var count = 0
            for (i in line.indices.reversed()) {
                if (line[i] == '\\') count++ else break
            }
            if (count % 2 == 1) {
                return Pair(line.substring(0, line.length - 1), true)
            }
        }
        return Pair(line, false)
    }
}
