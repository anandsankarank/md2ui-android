package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles standalone images: `![alt](url)` and `![alt](url){attributes}` (Priority 17).
 */
class ImageHandler : MarkdownLineHandler {
    override val priority: Int = 17

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (!trimmed.startsWith("![")) return false
        val bracketClose = trimmed.indexOf(']')
        if (bracketClose == -1) return false
        val afterBracket = bracketClose + 1
        if (afterBracket >= trimmed.length || trimmed[afterBracket] != '(') return false
        val parenClose = trimmed.indexOf(')', afterBracket)
        return parenClose != -1
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val bracketClose = trimmed.indexOf(']')
        val afterBracket = bracketClose + 1
        val parenClose = trimmed.indexOf(')', afterBracket)

        val alt = trimmed.substring(2, bracketClose)
        val url = trimmed.substring(afterBracket + 1, parenClose).trim()

        context.closeImplicitBlocks()

        val tag = MarkdownTag.Image(
            url = url,
            alt = alt,
            title = null
        )
        context.startElement(tag)
        context.endElement(tag)
    }
}
