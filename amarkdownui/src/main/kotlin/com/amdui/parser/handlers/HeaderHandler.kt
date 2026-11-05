package com.amdui.parser.handlers

import com.amdui.entity.MarkdownMetricDelta
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles ATX headings (`# H1` .. `###### H6`) and KPI metric trend headers (ADR 016). Priority: 16.
 */
class HeaderHandler : MarkdownLineHandler {
    override val priority: Int = 16

    private val headerRegex = Regex("""^(#{1,6})\s+(.+)$""")

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return headerRegex.matches(trimmed)
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val match = headerRegex.matchEntire(trimmed) ?: return
        context.closeImplicitBlocks()
        val level = match.groupValues[1].length
        val rawContent = match.groupValues[2]

        val (cleanText, metric) = MarkdownMetricDelta.parse(rawContent)
        val headerTag = MarkdownTag.Header(
            level = level,
            text = cleanText,
            metric = metric
        )
        context.startElement(headerTag)
        context.endElement(headerTag)
    }
}
