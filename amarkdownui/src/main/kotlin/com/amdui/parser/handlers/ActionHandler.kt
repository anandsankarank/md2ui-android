package com.amdui.parser.handlers

import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Handles multi-line action button blocks (`!!! button ... !!!`). Priority: 8.
 */
class ActionHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 11

    private var inActionBlock = false
    private var inBody = false
    private var actionId = ""
    private var triggerStr: String? = null
    private var styleStr: String = "primary"
    private var contentLines = mutableListOf<String>()
    private val attributes = mutableMapOf<String, String>()

    override fun reset() {
        inActionBlock = false
        inBody = false
        actionId = ""
        triggerStr = null
        styleStr = "primary"
        contentLines.clear()
        attributes.clear()
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inActionBlock) {
            emitAction(context)
        }
    }

    private fun emitAction(context: MarkdownParserContext) {
        inActionBlock = false
        inBody = false
        val label = contentLines.joinToString("\n").trim()
        val trigger = triggerStr?.let { MarkdownAction.Trigger.parse(it) }
        val action = MarkdownAction(
            id = actionId.ifEmpty { "action_${context.currentLineNumber}" },
            label = label.ifEmpty { "Action" },
            trigger = trigger,
            style = MarkdownAction.Style.fromString(styleStr, attributes),
            attributes = attributes.toMap()
        )
        val tag = MarkdownTag.Action(action)
        context.startElement(tag)
        context.endElement(tag)
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inActionBlock || trimmed.startsWith("!!!")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inActionBlock && trimmed.startsWith("!!!")) {
            inActionBlock = true
            inBody = false
            actionId = trimmed.substring(3).trim()
            contentLines.clear()
            attributes.clear()
            triggerStr = null
            styleStr = "primary"
            return
        }

        if (inActionBlock && trimmed == "!!!") {
            emitAction(context)
            return
        }

        if (inActionBlock) {
            if (trimmed == "---") {
                inBody = true
                return
            }
            if (inBody) {
                contentLines.add(line)
            } else {
                when {
                    trimmed.startsWith("trigger:") -> triggerStr = trimmed.substringAfter("trigger:").trim()
                    trimmed.startsWith("style:") -> styleStr = trimmed.substringAfter("style:").trim()
                    trimmed.startsWith("full:") -> attributes["full"] = trimmed.substringAfter("full:").trim()
                    trimmed.contains(':') -> {
                        val k = trimmed.substringBefore(':').trim()
                        val v = trimmed.substringAfter(':').trim()
                        attributes[k] = v
                    }
                    else -> {}
                }
            }
        }
    }
}
