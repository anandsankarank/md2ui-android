package com.amdui.parser.handlers

import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Intercepts modal and full-screen panel definitions (`>>> sheetId`). Priority: 1.
 */
class MarkdownPanelHandler : MarkdownLineHandler {
    override val priority: Int = 1

    private var inPanel = false
    private var panelId = ""
    private var title = ""
    private var displayMode = "sheet"
    private val buffer = StringBuilder()

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inPanel || trimmed.startsWith(">>>")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inPanel && trimmed.startsWith(">>>")) {
            inPanel = true
            panelId = trimmed.substring(3).trim()
            title = "Panel"
            displayMode = "sheet"
            buffer.clear()
            return
        }

        if (inPanel && trimmed == ">>>") {
            inPanel = false
            context.registerPanelDefinition(panelId, buffer.toString(), title, displayMode)
            buffer.clear()
            return
        }

        if (inPanel) {
            when {
                trimmed.startsWith("title:") -> title = trimmed.substringAfter("title:").trim().trim('"', '\'')
                trimmed.startsWith("displayMode:") -> displayMode = trimmed.substringAfter("displayMode:").trim()
                trimmed == "---" -> {}
                else -> buffer.append(line).append("\n")
            }
        }
    }
}
