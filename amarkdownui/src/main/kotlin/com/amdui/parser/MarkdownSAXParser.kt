package com.amdui.parser

import com.amdui.entity.MarkdownRule
import com.amdui.entity.MarkdownTag
import com.amdui.entity.MarkdownVariable

/**
 * Listener interface for streaming SAX parser events.
 */
interface MarkdownSAXParserListener {
    fun onStartElement(tag: MarkdownTag, lineNumber: Int)
    fun onEndElement(tag: MarkdownTag, lineNumber: Int)
    fun onCharacters(text: String, lineNumber: Int)
}

/**
 * High-performance streaming SAX-style Markdown parser for A-MDUI (ADR 001).
 */
class MarkdownSAXParser(
    private val registry: MarkdownHandlerRegistry = MarkdownHandlerRegistry.createDefault()
) {
    var listener: MarkdownSAXParserListener? = null

    val variables = mutableMapOf<String, MarkdownVariable>()
    val parsedRecords = mutableMapOf<String, List<Map<String, MarkdownVariable>>>()
    val rules = mutableListOf<MarkdownRule>()
    val panelDefinitions = mutableMapOf<String, PanelData>()
    val footnoteDefinitions = mutableMapOf<String, String>()

    data class PanelData(val title: String, val displayMode: String, val rawMarkdown: String)

    fun setVariable(key: String, value: MarkdownVariable) {
        variables[key] = value
        val flattened = value.flatten(key)
        variables.putAll(flattened)
    }

    fun parse(markdown: String) {
        val lines = markdown.lines()
        var currentLineIndex = 0

        val context = object : MarkdownParserContext {
            override val currentLineNumber: Int
                get() = currentLineIndex + 1

            override val variables: Map<String, MarkdownVariable>
                get() = this@MarkdownSAXParser.variables

            override val parsedRecords: MutableMap<String, List<Map<String, MarkdownVariable>>>
                get() = this@MarkdownSAXParser.parsedRecords

            override fun startElement(tag: MarkdownTag) {
                listener?.onStartElement(tag, currentLineNumber)
            }

            override fun endElement(tag: MarkdownTag) {
                listener?.onEndElement(tag, currentLineNumber)
            }

            override fun characters(text: String) {
                listener?.onCharacters(text, currentLineNumber)
            }

            override fun setVariable(key: String, value: MarkdownVariable) {
                this@MarkdownSAXParser.variables[key] = value
                val flattened = value.flatten(key)
                this@MarkdownSAXParser.variables.putAll(flattened)
            }

            override fun addRule(rule: MarkdownRule) {
                this@MarkdownSAXParser.rules.add(rule)
            }

            override fun registerPanelDefinition(id: String, rawContent: String, title: String, displayMode: String) {
                this@MarkdownSAXParser.panelDefinitions[id] = PanelData(title, displayMode, rawContent)
            }

            override fun registerFootnoteDefinition(id: String, text: String) {
                this@MarkdownSAXParser.footnoteDefinitions[id] = text
            }

            override fun closeImplicitBlocks(excluding: MarkdownLineHandler?) {
                for (handler in registry.getHandlers()) {
                    if (handler !== excluding && handler is MarkdownImplicitCloseHandler) {
                        handler.close(this)
                    }
                }
            }

            override fun processLine(line: String) {
                val handler = registry.findHandler(line, this)
                handler?.handle(line, this)
            }
        }

        // Reset all resettable handlers before starting parse
        for (handler in registry.getHandlers()) {
            if (handler is MarkdownResettableHandler) {
                handler.reset()
            }
        }

        for (i in lines.indices) {
            currentLineIndex = i
            val line = lines[i]
            val handler = registry.findHandler(line, context)
            handler?.handle(line, context)
        }

        // Finalize all finalizable handlers
        for (handler in registry.getHandlers()) {
            if (handler is MarkdownFinalizableHandler) {
                handler.finalize(context)
            }
        }

        // Close any remaining implicit blocks at EOF
        context.closeImplicitBlocks(excluding = null)
    }

    companion object {
        fun lint(markdown: String): List<MarkdownParserDiagnostic> = MarkdownFenceLinter.lint(markdown)
    }
}
