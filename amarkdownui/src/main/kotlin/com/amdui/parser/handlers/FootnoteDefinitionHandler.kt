package com.amdui.parser.handlers

import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles footnote definitions: `[^id]: text` (Priority 15).
 */
class FootnoteDefinitionHandler : MarkdownLineHandler {
    override val priority: Int = 15

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (!trimmed.startsWith("[^")) return false
        val bracketClose = trimmed.indexOf(']')
        if (bracketClose == -1 || bracketClose <= 2) return false
        val afterBracket = bracketClose + 1
        return afterBracket < trimmed.length && trimmed[afterBracket] == ':'
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val bracketClose = trimmed.indexOf(']')
        val id = trimmed.substring(2, bracketClose)
        val text = trimmed.substring(bracketClose + 2).trim()

        context.closeImplicitBlocks()
        // Register footnote text in context if needed or emit as a small note
        context.characters("[$id]: $text")
    }
}
