package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownImplicitCloseHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles unordered and ordered lists with nesting. Priority: 13.
 */
class ListHandler : MarkdownLineHandler, MarkdownImplicitCloseHandler {
    override val priority: Int = 13

    private val unorderedRegex = Regex("""^(\s*)[-*+]\s+(.*)$""")
    private val orderedRegex = Regex("""^(\s*)(\d+)\.\s+(.*)$""")

    private var activeListTag: MarkdownTag.ListTag? = null
    private var activeItemTag: MarkdownTag.ListItem? = null

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        return unorderedRegex.matches(line) || orderedRegex.matches(line)
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val uMatch = unorderedRegex.matchEntire(line)
        val oMatch = orderedRegex.matchEntire(line)

        val isOrdered = oMatch != null
        val number = oMatch?.groupValues?.get(2)?.toIntOrNull()
        val text = (oMatch?.groupValues?.get(3) ?: uMatch?.groupValues?.get(2) ?: "").trim()
        val indent = (oMatch?.groupValues?.get(1) ?: uMatch?.groupValues?.get(1) ?: "").length
        val depth = indent / 2

        if (activeListTag == null || activeListTag?.isOrdered != isOrdered || activeListTag?.depth != depth) {
            close(context)
            val listTag = MarkdownTag.ListTag(isOrdered, depth)
            activeListTag = listTag
            context.startElement(listTag)
        }

        if (activeItemTag != null) {
            context.endElement(activeItemTag!!)
        }

        val itemTag = MarkdownTag.ListItem(number)
        activeItemTag = itemTag
        context.startElement(itemTag)
        context.characters(text)
    }

    override fun close(context: MarkdownParserContext) {
        if (activeItemTag != null) {
            context.endElement(activeItemTag!!)
            activeItemTag = null
        }
        if (activeListTag != null) {
            context.endElement(activeListTag!!)
            activeListTag = null
        }
    }
}
