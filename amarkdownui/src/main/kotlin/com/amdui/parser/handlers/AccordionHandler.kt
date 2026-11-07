package com.amdui.parser.handlers

import com.amdui.entity.MarkdownAccordion
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Handles collapsible disclosure accordion blocks (`^^^ id [open] ... vvv ... ^^^`). Priority: 7.
 * Conforms 1:1 to AMDUI specification and Swift/Web two-zone implementations.
 */
class AccordionHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 9

    private enum class ItemPhase {
        PROPERTIES,
        DEFAULT_VIEW,
        EXPANDED_VIEW
    }

    private class ActiveAccordion(
        val id: String,
        val initiallyOpen: Boolean,
        var phase: ItemPhase = ItemPhase.PROPERTIES,
        var style: MarkdownAccordion.Style = MarkdownAccordion.Style.Chevron,
        var title: String = "",
        var startEmitted: Boolean = false
    )

    private var currentItem: ActiveAccordion? = null

    override fun reset() {
        currentItem = null
    }

    override fun finalize(context: MarkdownParserContext) {
        val item = currentItem ?: return
        closeItem(item, context)
        currentItem = null
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (trimmed.startsWith("^^^")) return true
        val item = currentItem ?: return false

        return when (item.phase) {
            ItemPhase.PROPERTIES -> {
                if (trimmed.isEmpty()) {
                    false
                } else if (trimmed == "---" || trimmed == "vvv" || trimmed.startsWith("style:", ignoreCase = true)) {
                    true
                } else {
                    // Non-property line -> starts default view content!
                    ensureStartEmitted(item, context)
                    item.phase = ItemPhase.DEFAULT_VIEW
                    false
                }
            }
            ItemPhase.DEFAULT_VIEW -> {
                trimmed == "vvv"
            }
            ItemPhase.EXPANDED_VIEW -> {
                false
            }
        }
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (trimmed == "^^^") {
            val item = currentItem ?: return
            closeItem(item, context)
            currentItem = null
            return
        }

        if (trimmed.startsWith("^^^")) {
            // Opening line: ^^^ id [open] or ^^^ id: title [open]
            // If an item is already open, implicitly close it (sequences)
            currentItem?.let { prev ->
                closeItem(prev, context)
                currentItem = null
            }

            val spec = trimmed.substring(3).trim()
            var isOpen = spec.endsWith(" open", ignoreCase = true)
            var cleanSpec = if (isOpen) spec.substring(0, spec.length - 5).trim() else spec
            var initialStyle = MarkdownAccordion.Style.Chevron
            if (cleanSpec.contains('[') && cleanSpec.endsWith(']')) {
                val openB = cleanSpec.indexOf('[')
                val flag = cleanSpec.substring(openB + 1, cleanSpec.length - 1).trim().lowercase()
                cleanSpec = cleanSpec.substring(0, openB).trim()
                if (flag == "open") {
                    isOpen = true
                } else if (flag == "showmore") {
                    initialStyle = MarkdownAccordion.Style.ShowMore
                }
            }

            val (id, title) = if (cleanSpec.contains(':')) {
                val i = cleanSpec.substringBefore(':').trim()
                val t = cleanSpec.substringAfter(':').trim().trim('"', '\'')
                Pair(i, t)
            } else {
                Pair(cleanSpec, "")
            }

            val validId = id.ifEmpty { "acc_${context.currentLineNumber}" }
            currentItem = ActiveAccordion(
                id = validId,
                initiallyOpen = isOpen,
                style = initialStyle,
                title = title
            )
            return
        }

        val item = currentItem ?: return

        when (item.phase) {
            ItemPhase.PROPERTIES -> {
                if (trimmed.startsWith("style:", ignoreCase = true)) {
                    val styleVal = trimmed.substring(6).trim()
                    item.style = MarkdownAccordion.Style.fromString(styleVal)
                } else if (trimmed == "---") {
                    ensureStartEmitted(item, context)
                    item.phase = ItemPhase.DEFAULT_VIEW
                } else if (trimmed == "vvv") {
                    ensureStartEmitted(item, context)
                    context.closeImplicitBlocks()
                    context.startElement(MarkdownTag.AccordionExpanded(item.id))
                    item.phase = ItemPhase.EXPANDED_VIEW
                }
            }
            ItemPhase.DEFAULT_VIEW -> {
                if (trimmed == "vvv") {
                    context.closeImplicitBlocks()
                    context.startElement(MarkdownTag.AccordionExpanded(item.id))
                    item.phase = ItemPhase.EXPANDED_VIEW
                }
            }
            ItemPhase.EXPANDED_VIEW -> {
                // Regular content lines are claimed and handled by Paragraph/List/Group handlers
            }
        }
    }

    private fun ensureStartEmitted(item: ActiveAccordion, context: MarkdownParserContext) {
        if (!item.startEmitted) {
            context.closeImplicitBlocks()
            context.startElement(MarkdownTag.Accordion(
                id = item.id,
                initiallyOpen = item.initiallyOpen,
                style = item.style,
                title = item.title
            ))
            item.startEmitted = true
        }
    }

    private fun closeItem(item: ActiveAccordion, context: MarkdownParserContext) {
        ensureStartEmitted(item, context)
        context.closeImplicitBlocks()
        context.endElement(MarkdownTag.Accordion(
            id = item.id,
            initiallyOpen = item.initiallyOpen,
            style = item.style,
            title = item.title
        ))
    }
}
