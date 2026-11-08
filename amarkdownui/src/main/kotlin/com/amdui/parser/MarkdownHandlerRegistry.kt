package com.amdui.parser

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Thread-safe handler registry managing the priority-ordered chain of responsibility (ADR 006).
 */
class MarkdownHandlerRegistry {

    private val handlers = CopyOnWriteArrayList<MarkdownLineHandler>()

    fun register(handler: MarkdownLineHandler) {
        handlers.add(handler)
        // Keep sorted by priority ascending
        val sorted = handlers.sortedBy { it.priority }
        handlers.clear()
        handlers.addAll(sorted)
    }

    fun unregister(handler: MarkdownLineHandler) {
        handlers.remove(handler)
    }

    fun getHandlers(): List<MarkdownLineHandler> = handlers

    fun findHandler(line: String, context: MarkdownParserContext): MarkdownLineHandler? {
        return handlers.firstOrNull { it.claims(line, context) }
    }

    companion object {
        fun createDefault(): MarkdownHandlerRegistry {
            return MarkdownHandlerRegistry().apply {
                val commentHandler = com.amdui.parser.handlers.CommentHandler()
                val codeBlockHandler = com.amdui.parser.handlers.CodeBlockHandler(commentHandler)
                commentHandler.codeBlockHandler = codeBlockHandler
                register(commentHandler)
                register(com.amdui.parser.handlers.MarkdownPanelHandler())
                register(com.amdui.parser.handlers.LoopHandler())
                register(com.amdui.parser.handlers.DataVariableHandler())
                register(com.amdui.parser.handlers.RuleDefinitionHandler())
                register(com.amdui.parser.handlers.MediaHandler())
                register(com.amdui.parser.handlers.GroupHandler())
                register(com.amdui.parser.handlers.MarkdownInputHandler())
                register(com.amdui.parser.handlers.AccordionHandler())
                register(com.amdui.parser.handlers.ConditionalHandler())
                register(com.amdui.parser.handlers.ActionHandler())
                register(codeBlockHandler)
                register(com.amdui.parser.handlers.EmptyLineHandler())
                register(com.amdui.parser.handlers.BlockquoteHandler())
                register(com.amdui.parser.handlers.ListHandler())
                register(com.amdui.parser.handlers.TableRowHandler())
                register(com.amdui.parser.handlers.FootnoteDefinitionHandler())
                register(com.amdui.parser.handlers.HeaderHandler())
                register(com.amdui.parser.handlers.ImageHandler())
                register(com.amdui.parser.handlers.ActionLinkHandler())
                register(com.amdui.parser.handlers.DividerHandler())
                register(com.amdui.parser.handlers.ParagraphHandler())
            }
        }
    }
}
