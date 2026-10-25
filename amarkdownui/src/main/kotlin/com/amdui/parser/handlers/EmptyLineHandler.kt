package com.amdui.parser.handlers

import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles empty / whitespace lines to close pending implicit blocks. Priority: 10.
 */
class EmptyLineHandler : MarkdownLineHandler {
    override val priority: Int = 11

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        return line.trim().isEmpty()
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        context.closeImplicitBlocks(excluding = this)
    }
}
