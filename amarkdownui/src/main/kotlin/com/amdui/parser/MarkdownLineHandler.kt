package com.amdui.parser

import com.amdui.entity.MarkdownRule
import com.amdui.entity.MarkdownTag
import com.amdui.entity.MarkdownVariable

/**
 * Context protocol passed to line and inline handlers during parsing.
 */
interface MarkdownParserContext {
    val currentLineNumber: Int
    val variables: Map<String, MarkdownVariable>
    val parsedRecords: MutableMap<String, List<Map<String, MarkdownVariable>>>

    fun startElement(tag: MarkdownTag)
    fun endElement(tag: MarkdownTag)
    fun characters(text: String)

    fun setVariable(key: String, value: MarkdownVariable)
    fun addRule(rule: MarkdownRule)

    fun registerPanelDefinition(id: String, rawContent: String, title: String, displayMode: String)
    fun registerFootnoteDefinition(id: String, text: String)
    fun closeImplicitBlocks(excluding: MarkdownLineHandler? = null)
    fun processLine(line: String)
}

/**
 * Interface for priority-ordered line handlers.
 */
interface MarkdownLineHandler {
    val priority: Int

    fun claims(line: String, context: MarkdownParserContext): Boolean
    fun handle(line: String, context: MarkdownParserContext)
}

/**
 * Handshake protocol for blocks that close implicitly when a new block starts.
 */
interface MarkdownImplicitCloseHandler {
    fun close(context: MarkdownParserContext)
}

/**
 * Interface for handlers that maintain state between parsing invocations and require resetting.
 */
interface MarkdownResettableHandler {
    fun reset()
}

/**
 * Interface for handlers that need to flush or finalize uncommitted state when parsing ends.
 */
interface MarkdownFinalizableHandler {
    fun finalize(context: MarkdownParserContext)
}
