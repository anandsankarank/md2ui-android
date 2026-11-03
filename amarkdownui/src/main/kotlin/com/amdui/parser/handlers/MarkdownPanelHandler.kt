package com.amdui.parser.handlers

import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Intercepts modal and full-screen panel definitions (`>>> sheetId`). Priority: 1.
 */
class MarkdownPanelHandler : MarkdownLineHandler, MarkdownFinalizableHandler, MarkdownResettableHandler {
    override val priority: Int = 1

    private var inPanel = false
    private var inHeader = true
    private var isInsideCodeBlock = false
    private var panelId = ""
    private var title = ""
    private var displayMode = "sheet"
    private val buffer = StringBuilder()

    override fun reset() {
        inPanel = false
        inHeader = true
        isInsideCodeBlock = false
        panelId = ""
        title = ""
        displayMode = "sheet"
        buffer.clear()
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inPanel && panelId.isNotEmpty()) {
            context.registerPanelDefinition(panelId, buffer.toString().trim(), title, displayMode)
            reset()
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inPanel || trimmed.startsWith(">>>")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inPanel && trimmed.startsWith(">>>") && trimmed.length > 3) {
            inPanel = true
            inHeader = true
            isInsideCodeBlock = false
            panelId = trimmed.substring(3).trim()
            title = ""
            displayMode = "sheet"
            buffer.clear()
            return
        }

        if (inPanel && inHeader) {
            val lower = trimmed.lowercase()
            when {
                lower.startsWith("title:") -> {
                    title = trimmed.substringAfter(':').trim().trim('"', '\'')
                    return
                }
                lower.startsWith("displaymode:") || lower.startsWith("mode:") || lower.startsWith("display:") -> {
                    displayMode = trimmed.substringAfter(':').trim().lowercase()
                    return
                }
                trimmed == "---" -> {
                    inHeader = false
                    return
                }
                trimmed == ">>>" -> {
                    inPanel = false
                    context.registerPanelDefinition(panelId, "", title, displayMode)
                    buffer.clear()
                    return
                }
                else -> {
                    inHeader = false
                    // Transition to body collection
                    buffer.append(line).append("\n")
                    return
                }
            }
        }

        if (inPanel && !inHeader) {
            if (trimmed.startsWith("```")) {
                isInsideCodeBlock = !isInsideCodeBlock
            }
            if (!isInsideCodeBlock && trimmed == ">>>") {
                inPanel = false
                context.registerPanelDefinition(panelId, buffer.toString().trim(), title, displayMode)
                buffer.clear()
                return
            } else if (!isInsideCodeBlock && trimmed.startsWith(">>>") && trimmed.length > 3) {
                // Another panel started directly without a closing >>>
                context.registerPanelDefinition(panelId, buffer.toString().trim(), title, displayMode)
                panelId = trimmed.substring(3).trim()
                title = ""
                displayMode = "sheet"
                inHeader = true
                buffer.clear()
                return
            }
            buffer.append(line).append("\n")
        }
    }
}

