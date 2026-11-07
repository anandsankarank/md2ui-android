package com.amdui.parser.handlers

import com.amdui.entity.MarkdownMediaKind
import com.amdui.entity.MarkdownMediaParser
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler

/**
 * Handles media containers: `::: video`, `::: audio`, `::: embed` (Priority 4).
 */
class MediaHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 6

    private var inMediaBlock = false
    private var currentKind: MarkdownMediaKind? = null
    private var currentURL: String = ""
    private var currentAttributes: MutableMap<String, String> = mutableMapOf()
    private var currentTitle: String? = null

    override fun reset() {
        inMediaBlock = false
        currentKind = null
        currentURL = ""
        currentAttributes.clear()
        currentTitle = null
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inMediaBlock) {
            val kind = currentKind
            if (kind != null && currentURL.isNotEmpty()) {
                emitMedia(kind, context)
            }
        }
        reset()
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (inMediaBlock) return true

        if (!trimmed.startsWith(":::")) return false
        val afterTriple = trimmed.substring(3).trim()
        val lower = afterTriple.lowercase()
        return lower.startsWith("video") || lower.startsWith("audio") || lower.startsWith("embed")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (inMediaBlock) {
            if (trimmed == ":::") {
                val kind = currentKind
                if (kind != null && currentURL.isNotEmpty()) {
                    emitMedia(kind, context)
                }
                inMediaBlock = false
                currentKind = null
                return
            }

            // Parse attribute line, URL, or caption
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://") || trimmed.startsWith("/")) {
                currentURL = trimmed
            } else if (trimmed.contains(':')) {
                val colonIdx = trimmed.indexOf(':')
                val key = trimmed.substring(0, colonIdx).trim().lowercase()
                val value = trimmed.substring(colonIdx + 1).trim()
                when (key) {
                    "title", "caption" -> currentTitle = MarkdownMediaParser.cleanQuotes(value)
                    "url", "src" -> currentURL = MarkdownMediaParser.cleanQuotes(value)
                    "http", "https" -> currentURL = trimmed
                    else -> currentAttributes[key] = MarkdownMediaParser.cleanQuotes(value)
                }
            } else if (trimmed.isNotEmpty()) {
                val lower = trimmed.lowercase()
                if (lower == "loop" || lower == "autoplay" || lower == "muted") {
                    currentAttributes[lower] = "true"
                } else if (currentTitle == null) {
                    currentTitle = trimmed
                }
            }
            return
        }

        if (!trimmed.startsWith(":::")) return
        val afterTriple = trimmed.substring(3).trim()
        val lower = afterTriple.lowercase()

        val kind = when {
            lower.startsWith("video") -> MarkdownMediaKind.Video
            lower.startsWith("audio") -> MarkdownMediaKind.Audio
            lower.startsWith("embed") -> MarkdownMediaKind.Embed
            else -> return
        }
        val prefixLen = 5
        val remainder = afterTriple.substring(prefixLen).trim()

        var content = remainder
        var isSingleLine = false
        if (content.endsWith(":::")) {
            content = content.dropLast(3).trim()
            isSingleLine = true
        }

        val attributes = MarkdownMediaParser.parseAttributes(content).toMutableMap()
        var url = attributes["src"] ?: attributes["url"] ?: ""
        if (url.isEmpty()) {
            val tokens = content.split(Regex("""\s+""")).filter { it.isNotEmpty() }
            val first = tokens.firstOrNull()
            if (first != null) {
                if (first.startsWith("http://") || first.startsWith("https://") || first.startsWith("/")) {
                    url = MarkdownMediaParser.cleanQuotes(first)
                } else if (!first.contains(':')) {
                    url = MarkdownMediaParser.cleanQuotes(first)
                }
            }
        }

        if (isSingleLine) {
            val media = MarkdownMediaParser.buildMedia(
                kind = kind,
                url = url,
                defaultTitle = attributes["title"] ?: attributes["caption"],
                attributes = attributes
            )
            context.closeImplicitBlocks()
            val tag = MarkdownTag.Media(media)
            context.startElement(tag)
            context.endElement(tag)
        } else {
            context.closeImplicitBlocks()
            inMediaBlock = true
            currentKind = kind
            currentURL = url
            currentAttributes = attributes
            currentTitle = attributes["title"] ?: attributes["caption"]
        }
    }

    private fun emitMedia(kind: MarkdownMediaKind, context: MarkdownParserContext) {
        val media = MarkdownMediaParser.buildMedia(
            kind = kind,
            url = currentURL,
            defaultTitle = currentTitle,
            attributes = currentAttributes
        )
        context.closeImplicitBlocks()
        val tag = MarkdownTag.Media(media)
        context.startElement(tag)
        context.endElement(tag)
    }
}
