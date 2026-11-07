package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles fenced code blocks (```code```). Priority: 1 (shields code blocks from directives).
 */
class CodeBlockHandler : MarkdownLineHandler {
    override val priority: Int = 2

    private var inCodeBlock = false
    private var language: String? = null
    private val buffer = StringBuilder()

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inCodeBlock || trimmed.startsWith("```")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inCodeBlock && trimmed.startsWith("```")) {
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
