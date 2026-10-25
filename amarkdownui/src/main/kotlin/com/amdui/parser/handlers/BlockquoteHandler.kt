package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownImplicitCloseHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles blockquote lines (`> quote`). Priority: 11.
 */
class BlockquoteHandler : MarkdownLineHandler, MarkdownImplicitCloseHandler {
    override val priority: Int = 12

    private var inBlockquote = false

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        return line.trim().startsWith(">")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        if (!inBlockquote) {
            inBlockquote = true
            context.startElement(MarkdownTag.Blockquote)
        }
        val quoteContent = line.trim().substring(1).trim()
        if (quoteContent.isNotEmpty()) {
            context.characters(quoteContent)
        }
    }

    override fun close(context: MarkdownParserContext) {
        if (inBlockquote) {
            inBlockquote = false
            context.endElement(MarkdownTag.Blockquote)
        }
    }
}
