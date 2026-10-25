package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import java.util.ArrayDeque

/**
 * Handles conditional layout blocks (`||| condition ... else: ... |||`). Priority: 7.
 */
class ConditionalHandler : MarkdownLineHandler {
    override val priority: Int = 8

    private val openConditionals = ArrayDeque<MarkdownTag.Conditional>()

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("|||") || (openConditionals.isNotEmpty() && trimmed.startsWith("else:"))
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (trimmed == "|||") {
            context.closeImplicitBlocks()
            if (openConditionals.isNotEmpty()) {
                val cond = openConditionals.pop()
                context.endElement(cond)
            }
            return
        }

        if (trimmed.startsWith("else:")) {
            context.closeImplicitBlocks()
            context.startElement(MarkdownTag.ConditionalElse)
            return
        }

        context.closeImplicitBlocks()
        val condition = trimmed.substring(3).trim()
        val tag = MarkdownTag.Conditional(condition)
        openConditionals.push(tag)
        context.startElement(tag)
    }
}
