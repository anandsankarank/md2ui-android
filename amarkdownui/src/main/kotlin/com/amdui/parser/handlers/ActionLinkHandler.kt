package com.amdui.parser.handlers

import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles standalone action links and single-line button rows with spacers and equal split (ADR 010, ADR 015). Priority: 18.
 * Supports nested parentheses in destinations (e.g. UUID()) and attributes (e.g. empty(field)).
 */
class ActionLinkHandler : MarkdownLineHandler {
    override val priority: Int = 18

    data class ParsedActionToken(
        val label: String,
        val destination: String,
        val attributes: Map<String, String>,
        val isSpacer: Boolean = false,
        val isEqual: Boolean = false
    )

    private fun parseAttributes(raw: String, map: MutableMap<String, String>) {
        var items = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var parenDepth = 0
        for (ch in raw) {
            if (ch == '"' || ch == '\'') {
                inQuotes = !inQuotes
                cur.append(ch)
            } else if (ch == '(' && !inQuotes) {
                parenDepth++
                cur.append(ch)
            } else if (ch == ')' && !inQuotes) {
                if (parenDepth > 0) parenDepth--
                cur.append(ch)
            } else if (ch == ',' && !inQuotes && parenDepth == 0) {
                if (cur.isNotBlank()) items.add(cur.toString().trim())
                cur.clear()
            } else {
                cur.append(ch)
            }
        }
        if (cur.isNotBlank()) items.add(cur.toString().trim())

        // If there were no commas, fall back to space-separated tokenization (respecting quotes & parens)
        if (items.size <= 1 && !raw.contains(',')) {
            val spaceTokens = mutableListOf<String>()
            val token = StringBuilder()
            inQuotes = false
            parenDepth = 0
            for (ch in raw) {
                if (ch == '"' || ch == '\'') {
                    inQuotes = !inQuotes
                    token.append(ch)
                } else if (ch == '(' && !inQuotes) {
                    parenDepth++
                    token.append(ch)
                } else if (ch == ')' && !inQuotes) {
                    if (parenDepth > 0) parenDepth--
                    token.append(ch)
                } else if (ch.isWhitespace() && !inQuotes && parenDepth == 0) {
                    if (token.isNotBlank()) {
                        spaceTokens.add(token.toString().trim())
                        token.clear()
                    }
                } else {
                    token.append(ch)
                }
            }
            if (token.isNotBlank()) spaceTokens.add(token.toString().trim())
            items = spaceTokens
        }

        for (item in items) {
            if (item.contains(':')) {
                val k = item.substringBefore(':').trim().lowercase()
                val v = item.substringAfter(':').trim().trim('"', '\'')
                map[k] = v
            } else {
                val lower = item.lowercase()
                map[lower] = "true"
            }
        }
    }

    private fun tokenize(line: String): List<ParsedActionToken>? {
        val trimmed = line.trim()
        val tokens = mutableListOf<ParsedActionToken>()
        var cursor = 0
        val len = trimmed.length

        while (cursor < len) {
            while (cursor < len && trimmed[cursor].isWhitespace()) cursor++
            if (cursor >= len) break

            // Check for spacer: "..."
            if (cursor + 2 < len && trimmed.substring(cursor, cursor + 3) == "...") {
                var dotEnd = cursor
                while (dotEnd < len && trimmed[dotEnd] == '.') dotEnd++
                tokens.add(ParsedActionToken("", "", emptyMap(), isSpacer = true))
                cursor = dotEnd
                continue
            }

            // Check for equal: "="
            if (trimmed[cursor] == '=') {
                tokens.add(ParsedActionToken("", "", emptyMap(), isEqual = true))
                cursor++
                continue
            }

            // Check for action bracket: "["
            if (trimmed[cursor] == '[') {
                if (cursor + 1 < len && trimmed[cursor + 1] == '^') return null // Footnote reference
                val closeBracket = trimmed.indexOf(']', cursor + 1)
                if (closeBracket == -1) return null
                val label = trimmed.substring(cursor + 1, closeBracket)
                var nextIdx = closeBracket + 1

                // Optional URL: (url) with nested parenthesis depth tracking
                var destination = ""
                var lookahead = nextIdx
                while (lookahead < len && trimmed[lookahead].isWhitespace()) lookahead++
                if (lookahead < len && trimmed[lookahead] == '(') {
                    val parenStart = lookahead + 1
                    var depth = 1
                    var scan = parenStart
                    var parenClose = -1
                    while (scan < len) {
                        if (trimmed[scan] == '(') depth++
                        else if (trimmed[scan] == ')') {
                            depth--
                            if (depth == 0) {
                                parenClose = scan
                                break
                            }
                        }
                        scan++
                    }
                    if (parenClose == -1) return null
                    destination = trimmed.substring(parenStart, parenClose).trim()
                    nextIdx = parenClose + 1
                }

                // Optional attributes: {attrs} with nested parenthesis and quote tracking
                val attrMap = mutableMapOf<String, String>()
                lookahead = nextIdx
                while (lookahead < len && trimmed[lookahead].isWhitespace()) lookahead++
                if (lookahead < len && trimmed[lookahead] == '{') {
                    val attrStart = lookahead + 1
                    var inQuotes = false
                    var scan = attrStart
                    var attrClose = -1
                    while (scan < len) {
                        if (trimmed[scan] == '"' || trimmed[scan] == '\'') inQuotes = !inQuotes
                        else if (trimmed[scan] == '}' && !inQuotes) {
                            attrClose = scan
                            break
                        }
                        scan++
                    }
                    if (attrClose == -1) return null
                    val rawAttrs = trimmed.substring(attrStart, attrClose).trim()
                    parseAttributes(rawAttrs, attrMap)
                    nextIdx = attrClose + 1
                }

                // Validate that this is indeed an action
                val isAction = destination.contains("action:") || destination.contains("event:") ||
                        destination.contains("open-panel:") || destination.contains("panel:") ||
                        destination.contains("set:") || destination.contains("toggle:") ||
                        destination.contains("insert:") || destination.contains("delete:") ||
                        destination.contains("remove:") || destination.contains("clear:") ||
                        destination.equals("dismiss", ignoreCase = true) || destination.equals("close", ignoreCase = true) ||
                        attrMap.containsKey("style") || attrMap.containsKey("primary") ||
                        attrMap.containsKey("secondary") || attrMap.containsKey("ghost") ||
                        attrMap.containsKey("destructive") || attrMap.containsKey("disabled") ||
                        attrMap.containsKey("chevron") || attrMap.containsKey("list") ||
                        attrMap.containsKey("cell") || attrMap.containsKey("tableview") ||
                        attrMap.containsKey("processing")

                if (!isAction && destination.isEmpty() && attrMap.isEmpty()) return null

                tokens.add(ParsedActionToken(label, destination, attrMap))
                cursor = nextIdx
                continue
            }

            return null
        }
        return if (tokens.any { !it.isSpacer && !it.isEqual }) tokens else null
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (!trimmed.startsWith("[") && !trimmed.startsWith("...")) return false
        return tokenize(trimmed) != null
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val tokens = tokenize(trimmed) ?: return
        context.closeImplicitBlocks()

        val rowEntries = mutableListOf<MarkdownAction?>() // null represents a flexible `...` spacer
        var actionCount = 0
        var hasSpacer = false
        var hasEqualSplit = false

        for (token in tokens) {
            if (token.isSpacer) {
                hasSpacer = true
                rowEntries.add(null)
                continue
            }
            if (token.isEqual) {
                hasEqualSplit = true
                continue
            }

            val resolvedStyle = when {
                token.attributes.containsKey("chevron") -> "chevron"
                token.attributes.containsKey("list") -> "chevron"
                token.attributes.containsKey("cell") -> "chevron"
                token.attributes.containsKey("tableview") -> "chevron"
                token.attributes.containsKey("tableviewcell") -> "chevron"
                token.attributes.containsKey("ghost") -> "ghost"
                token.attributes.containsKey("destructive") -> "destructive"
                token.attributes.containsKey("secondary") -> "secondary"
                token.attributes.containsKey("outline") -> "outline"
                token.attributes.containsKey("plain") -> "plain"
                token.attributes.containsKey("chip") -> "chip"
                token.attributes.containsKey("processing") -> "processing"
                token.attributes.containsKey("primary") -> "primary"
                token.attributes.containsKey("style") -> token.attributes["style"]!!
                else -> "primary"
            }
            val style = MarkdownAction.Style.fromString(resolvedStyle, token.attributes)
            val trigger = MarkdownAction.Trigger.parse(token.destination)

            rowEntries.add(
                MarkdownAction(
                    id = token.destination.substringAfter(':'),
                    label = token.label,
                    trigger = trigger,
                    style = style,
                    attributes = token.attributes
                )
            )
            actionCount++
        }

        if (actionCount == 0) return

        // If multiple actions or spacer/split on line, wrap in a single-line Row/Auto group
        if (actionCount > 1 || hasSpacer || hasEqualSplit) {
            val layout = if (hasEqualSplit && !hasSpacer) MarkdownGroup.Layout.Auto else MarkdownGroup.Layout.Row
            val groupTag = MarkdownTag.Group(
                layout = layout,
                style = MarkdownGroup.Style.Plain
            )
            context.startElement(groupTag)
            for (entry in rowEntries) {
                if (entry == null) {
                    val spacerTag = MarkdownTag.Group(
                        layout = MarkdownGroup.Layout.Column,
                        style = MarkdownGroup.Style.Spacer()
                    )
                    context.startElement(spacerTag)
                    context.endElement(spacerTag)
                } else {
                    val actionTag = MarkdownTag.Action(entry)
                    context.startElement(actionTag)
                    context.endElement(actionTag)
                }
            }
            context.endElement(groupTag)
        } else {
            // Single standalone action
            val singleAction = rowEntries.firstNotNullOf { it }
            val actionTag = MarkdownTag.Action(singleAction)
            context.startElement(actionTag)
            context.endElement(actionTag)
        }
    }
}
