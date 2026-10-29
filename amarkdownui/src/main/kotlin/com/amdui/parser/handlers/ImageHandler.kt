package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles standalone images: `![alt](url)` and `![alt](url){attributes}` (Priority 17).
 */
class ImageHandler : MarkdownLineHandler {
    override val priority: Int = 17

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (!trimmed.startsWith("![")) return false
        val bracketClose = trimmed.indexOf(']')
        if (bracketClose == -1) return false
        val afterBracket = bracketClose + 1
        if (afterBracket >= trimmed.length || trimmed[afterBracket] != '(') return false
        val parenClose = trimmed.indexOf(')', afterBracket)
        return parenClose != -1
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val bracketClose = trimmed.indexOf(']')
        val afterBracket = bracketClose + 1
        val parenClose = trimmed.indexOf(')', afterBracket)

        val alt = trimmed.substring(2, bracketClose)
        val url = trimmed.substring(afterBracket + 1, parenClose).trim()

        var attrWidth: Double? = null
        var attrHeight: Double? = null
        var attrShape: String = "rounded"

        var attrIndex = parenClose + 1
        while (attrIndex < trimmed.length && trimmed[attrIndex] == ' ') {
            attrIndex++
        }
        if (attrIndex < trimmed.length && trimmed[attrIndex] == '{' && trimmed.endsWith("}")) {
            val attrContent = trimmed.substring(attrIndex + 1, trimmed.length - 1).trim()
            for (part in attrContent.split(Regex("""\s+"""))) {
                val kv = part.split(':')
                if (kv.size == 2) {
                    val key = kv[0].trim().lowercase()
                    val value = kv[1].trim()
                    when (key) {
                        "style" -> attrShape = value
                        "width" -> attrWidth = value.toDoubleOrNull()
                        "height" -> attrHeight = value.toDoubleOrNull()
                        "size" -> {
                            if (value.contains('x')) {
                                attrWidth = value.substringBefore('x').toDoubleOrNull()
                                attrHeight = value.substringAfter('x').toDoubleOrNull()
                            } else {
                                val d = value.toDoubleOrNull()
                                attrWidth = d
                                attrHeight = d
                            }
                        }
                    }
                }
            }
        }

        context.closeImplicitBlocks()

        val tag = MarkdownTag.Image(
            url = url,
            alt = alt,
            title = null,
            width = attrWidth,
            height = attrHeight,
            shape = attrShape
        )
        context.startElement(tag)
        context.endElement(tag)
    }
}
