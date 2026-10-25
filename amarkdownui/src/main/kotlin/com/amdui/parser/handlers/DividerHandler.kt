package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles thematic breaks (`---`, `***`, `___`) and full-bleed section dividers (`===`) (Priority 19).
 */
class DividerHandler : MarkdownLineHandler {
    override val priority: Int = 19

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (trimmed == "===") return true
        return isThematicBreak(trimmed)
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        context.closeImplicitBlocks()

        val isFullBleed = (trimmed == "===")
        val tag = MarkdownTag.Divider(isFullBleed = isFullBleed)
        context.startElement(tag)
        context.endElement(tag)
    }

    private fun isThematicBreak(trimmed: String): Boolean {
        if (trimmed.isEmpty()) return false
        val nonSpace = trimmed.filter { it != ' ' }
        if (nonSpace.length < 3) return false
        val first = nonSpace[0]
        if (first != '-' && first != '*' && first != '_') return false
        if (!nonSpace.all { it == first }) return false
        return trimmed.all { it == first || it == ' ' }
    }
}
