package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Handles fenced code blocks (```code```). Priority: 1 (shields code blocks from comments and directives).
 */
class CodeBlockHandler(
    var commentHandler: CommentHandler? = null
) : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 1

    var inCodeBlock: Boolean = false
        private set
    private var language: String? = null
    private val buffer = StringBuilder()

    override fun reset() {
        inCodeBlock = false
        language = null
        buffer.clear()
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inCodeBlock) {
            inCodeBlock = false
            val tag = MarkdownTag.CodeBlock(language, buffer.toString())
            context.startElement(tag)
            context.endElement(tag)
            buffer.clear()
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        if (commentHandler?.inBlockComment == true) return false
        val trimmed = line.trim()
        return inCodeBlock || trimmed.startsWith("```")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inCodeBlock && trimmed.startsWith("```")) {
            context.closeImplicitBlocks(excluding = this)
            inCodeBlock = true
            language = trimmed.substring(3).trim().ifEmpty { null }
            buffer.clear()
            return
        }

        if (inCodeBlock && trimmed.startsWith("```")) {
            inCodeBlock = false
            val tag = MarkdownTag.CodeBlock(language, buffer.toString())
            context.startElement(tag)
            context.endElement(tag)
            buffer.clear()
            return
        }

        if (inCodeBlock) {
            buffer.append(line).append("\n")
        }
    }
}
