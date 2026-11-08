package com.amdui.parser.handlers

import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownImplicitCloseHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler
import java.util.ArrayDeque

/**
 * Handles container grouping syntax (`::: style` and `:::`). Priority: 5.
 * 1:1 parity with Swift GroupHandler, supporting multi-line headers,
 * single-line groups (`::: style ### Content | Next`), `bg-image:` attributes,
 * and optional `---` separators.
 */
class GroupHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler, MarkdownImplicitCloseHandler {
    override val priority: Int = 7

    data class GroupFrame(
        var layout: MarkdownGroup.Layout,
        var style: MarkdownGroup.Style,
        var id: String? = null,
        val attributes: MutableMap<String, String> = mutableMapOf(),
        var inHeader: Boolean = true,
        var isStarted: Boolean = false
    ) {
        fun toTag(): MarkdownTag.Group = MarkdownTag.Group(
            layout = layout,
            style = style,
            id = id,
            attributes = attributes.toMap()
        )
    }

    data class SingleLineGroup(
        val frame: GroupFrame,
        val elements: List<String>
    )

    private val openGroups = ArrayDeque<GroupFrame>()

    override fun reset() {
        openGroups.clear()
    }

    override fun close(context: MarkdownParserContext) {
        commitPendingHeader(context)
    }

    override fun finalize(context: MarkdownParserContext) {
        while (openGroups.isNotEmpty()) {
            val frame = openGroups.pop()
            if (!frame.isStarted) {
                frame.isStarted = true
                frame.inHeader = false
                context.startElement(frame.toTag())
            }
            context.endElement(frame.toTag())
        }
    }

    private fun commitPendingHeader(context: MarkdownParserContext) {
        val top = openGroups.peek() ?: return
        if (top.inHeader) {
            top.inHeader = false
            if (!top.isStarted) {
                top.isStarted = true
                context.startElement(top.toTag())
            }
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (trimmed.startsWith(":::")) return true

        val top = openGroups.peek()
        if (top != null && top.inHeader) {
            if (isHeaderAttribute(trimmed)) {
                return true
            } else {
                // Non-attribute line ends the header: commit opening tag immediately
                commitPendingHeader(context)
                return false
            }
        }

        return false
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (trimmed == ":::") {
            context.closeImplicitBlocks(excluding = this)
            if (openGroups.isNotEmpty()) {
                val frame = openGroups.pop()
                if (!frame.isStarted) {
                    frame.isStarted = true
                    frame.inHeader = false
                    context.startElement(frame.toTag())
                }
                context.endElement(frame.toTag())
            }
            return
        }

        if (trimmed.startsWith(":::")) {
            val remainder = trimmed.substring(3).trim()

            // 1. Check for single-line group (::: style content | next)
            val singleLine = tryParseSingleLine(remainder)
            if (singleLine != null) {
                context.closeImplicitBlocks(excluding = this)
                commitPendingHeader(context)
                val tag = singleLine.frame.toTag()
                context.startElement(tag)
                for (element in singleLine.elements) {
                    context.processLine(element)
                    context.closeImplicitBlocks(excluding = this)
                }
                context.endElement(tag)
                return
            }

            // 2. Multi-line group opening
            context.closeImplicitBlocks(excluding = this)
            commitPendingHeader(context)

            val spec = remainder
            val parts = tokenize(spec)
            var layout = MarkdownGroup.Layout.Column
            var style: MarkdownGroup.Style = MarkdownGroup.Style.Plain
            val attributes = mutableMapOf<String, String>()

            val colsMatch = Regex("""columns[:=]\s*(\d+)""", RegexOption.IGNORE_CASE).find(spec)
            if (colsMatch != null) {
                attributes["columns"] = colsMatch.groupValues[1]
            }
            val minCellMatch = Regex("""(?:min-cell-width|min-width)[:=]\s*(\d+)""", RegexOption.IGNORE_CASE).find(spec)
            if (minCellMatch != null) {
                attributes["min-cell-width"] = minCellMatch.groupValues[1]
            }

            val ifParenMatch = Regex("""\(\s*if:\s*([^)]+)\)""", RegexOption.IGNORE_CASE).find(spec)
            if (ifParenMatch != null) {
                attributes["if"] = unquote(ifParenMatch.groupValues[1].trim())
            }
            val unlessParenMatch = Regex("""\(\s*unless:\s*([^)]+)\)""", RegexOption.IGNORE_CASE).find(spec)
            if (unlessParenMatch != null) {
                attributes["unless"] = unquote(unlessParenMatch.groupValues[1].trim())
            }

            var i = 0
            while (i < parts.size) {
                val part = parts[i]
                val cleanPart = part.trim('(', ')', ',')
                val lower = cleanPart.lowercase()

                if (lower == "if:") {
                    val hadLeadingParen = part.startsWith("(")
                    i++
                    if (i < parts.size && !attributes.containsKey("if")) {
                        var rawExpr = parts[i].trim()
                        i++
                        if (hadLeadingParen) {
                            while (!rawExpr.endsWith(")") && i < parts.size) {
                                rawExpr += " " + parts[i].trim()
                                i++
                            }
                            if (rawExpr.endsWith(")")) {
                                rawExpr = rawExpr.dropLast(1).trim()
                            }
                        } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                            while (i < parts.size && !isNextAttributeToken(parts[i])) {
                                rawExpr += " " + parts[i].trim()
                                i++
                            }
                        }
                        attributes["if"] = unquote(rawExpr.trimEnd(','))
                        continue
                    }
                    i++
                    continue
                }
                if (lower.startsWith("if:")) {
                    val hadLeadingParen = part.startsWith("(")
                    var rawExpr = part.trimStart('(').substring(3).trim()
                    i++
                    if (hadLeadingParen) {
                        while (!rawExpr.endsWith(")") && i < parts.size) {
                            rawExpr += " " + parts[i].trim()
                            i++
                        }
                        if (rawExpr.endsWith(")")) {
                            rawExpr = rawExpr.dropLast(1).trim()
                        }
                    } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                        while (i < parts.size && !isNextAttributeToken(parts[i])) {
                            rawExpr += " " + parts[i].trim()
                            i++
                        }
                    }
                    if (!attributes.containsKey("if")) {
                        attributes["if"] = unquote(rawExpr.trimEnd(','))
                    }
                    continue
                }

                if (lower == "unless:") {
                    val hadLeadingParen = part.startsWith("(")
                    i++
                    if (i < parts.size && !attributes.containsKey("unless")) {
                        var rawExpr = parts[i].trim()
                        i++
                        if (hadLeadingParen) {
                            while (!rawExpr.endsWith(")") && i < parts.size) {
                                rawExpr += " " + parts[i].trim()
                                i++
                            }
                            if (rawExpr.endsWith(")")) {
                                rawExpr = rawExpr.dropLast(1).trim()
                            }
                        } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                            while (i < parts.size && !isNextAttributeToken(parts[i])) {
                                rawExpr += " " + parts[i].trim()
                                i++
                            }
                        }
                        attributes["unless"] = unquote(rawExpr.trimEnd(','))
                        continue
                    }
                    i++
                    continue
                }
                if (lower.startsWith("unless:")) {
                    val hadLeadingParen = part.startsWith("(")
                    var rawExpr = part.trimStart('(').substring(7).trim()
                    i++
                    if (hadLeadingParen) {
                        while (!rawExpr.endsWith(")") && i < parts.size) {
                            rawExpr += " " + parts[i].trim()
                            i++
                        }
                        if (rawExpr.endsWith(")")) {
                            rawExpr = rawExpr.dropLast(1).trim()
                        }
                    } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                        while (i < parts.size && !isNextAttributeToken(parts[i])) {
                            rawExpr += " " + parts[i].trim()
                            i++
                        }
                    }
                    if (!attributes.containsKey("unless")) {
                        attributes["unless"] = unquote(rawExpr.trimEnd(','))
                    }
                    continue
                }

                if (lower == "selection:" || lower == "bind:") {
                    i++
                    if (i < parts.size) {
                        attributes["selection"] = parts[i].trim().trim('"', '\'')
                    }
                    i++
                    continue
                }
                if (lower.startsWith("selection:") || lower.startsWith("bind:")) {
                    val colonIdx = cleanPart.indexOf(':')
                    val afterColon = cleanPart.substring(colonIdx + 1).trim().trim('"', '\'')
                    if (afterColon.isNotEmpty()) {
                        attributes["selection"] = afterColon
                    } else if (i + 1 < parts.size) {
                        i++
                        attributes["selection"] = parts[i].trim().trim('"', '\'')
                    }
                    i++
                    continue
                }

                if (lower == "onselect:" || lower == "on-select:") {
                    i++
                    if (i < parts.size) {
                        val v = parts[i].trim().trim('"', '\'')
                        val existing = attributes["onSelect"]
                        attributes["onSelect"] = if (existing != null) "$existing;$v" else v
                    }
                    i++
                    continue
                }
                if (lower.startsWith("onselect:") || lower.startsWith("on-select:")) {
                    val colonIdx = cleanPart.indexOf(':')
                    val afterColon = cleanPart.substring(colonIdx + 1).trim().trim('"', '\'')
                    if (afterColon.isNotEmpty()) {
                        val existing = attributes["onSelect"]
                        attributes["onSelect"] = if (existing != null) "$existing;$afterColon" else afterColon
                    } else if (i + 1 < parts.size) {
                        i++
                        val v = parts[i].trim().trim('"', '\'')
                        val existing = attributes["onSelect"]
                        attributes["onSelect"] = if (existing != null) "$existing;$v" else v
                    }
                    i++
                    continue
                }

                if (lower == "trigger:") {
                    i++
                    if (i < parts.size) {
                        val v = parts[i].trim().trim('"', '\'')
                        val existing = attributes["trigger"]
                        attributes["trigger"] = if (existing != null) "$existing;$v" else v
                    }
                    i++
                    continue
                }
                if (lower.startsWith("trigger:")) {
                    val colonIdx = cleanPart.indexOf(':')
                    val afterColon = cleanPart.substring(colonIdx + 1).trim().trim('"', '\'')
                    if (afterColon.isNotEmpty()) {
                        val existing = attributes["trigger"]
                        attributes["trigger"] = if (existing != null) "$existing;$afterColon" else afterColon
                    } else if (i + 1 < parts.size) {
                        i++
                        val v = parts[i].trim().trim('"', '\'')
                        val existing = attributes["trigger"]
                        attributes["trigger"] = if (existing != null) "$existing;$v" else v
                    }
                    i++
                    continue
                }

                if (lower == "interactive") {
                    attributes["interactive"] = "true"
                    i++
                    continue
                }
                if (lower.startsWith("interactive:")) {
                    val v = cleanPart.substringAfter(':').trim().trim('"', '\'')
                    attributes["interactive"] = if (v.isEmpty()) "true" else v
                    i++
                    continue
                }

                if (cleanPart.startsWith("{") && cleanPart.endsWith("}") && cleanPart.length >= 2) {
                    val inside = cleanPart.substring(1, cleanPart.length - 1).trim()
                    val insideLower = inside.lowercase()
                    if (insideLower in setOf("same-color", "same", "monochrome", "mono", "shades")) {
                        attributes["color"] = insideLower
                    } else if (insideLower.startsWith("color:") || insideLower.startsWith("palette:")) {
                        attributes["color"] = inside.substringAfter(':').trim().trim('"', '\'')
                    } else {
                        style = MarkdownGroup.Style.fromString(inside, attributes)
                        attributes["style"] = inside
                    }
                    i++
                    continue
                }

                if (lower.startsWith("color:") || lower.startsWith("palette:")) {
                    val colonIdx = cleanPart.indexOf(':')
                    val afterColon = cleanPart.substring(colonIdx + 1).trim().trim('"', '\'')
                    if (afterColon.isNotEmpty()) {
                        attributes["color"] = afterColon
                    } else if (i + 1 < parts.size) {
                        i++
                        attributes["color"] = parts[i].trim().trim('"', '\'')
                    }
                    i++
                    continue
                }

                if (cleanPart.contains('=')) {
                    val k = cleanPart.substringBefore('=').trim().lowercase()
                    val v = cleanPart.substringAfter('=').trim().trim('"', '\'')
                    attributes[k] = v
                    i++
                    continue
                }

                val compound = resolveCompoundArchetype(cleanPart)
                if (compound != null) {
                    val s = if (compound.second.lowercase() == "skeleton") {
                        attributes["skeleton"] = "true"
                        MarkdownGroup.Style.fromString(compound.first, attributes)
                    } else if (compound.first.lowercase() == "skeleton") {
                        attributes["skeleton"] = "true"
                        MarkdownGroup.Style.fromString(compound.second, attributes)
                    } else {
                        MarkdownGroup.Style.fromString(compound.first, attributes)
                    }
                    if (s !is MarkdownGroup.Style.Custom || style == MarkdownGroup.Style.Plain) {
                        style = s
                    }
                    MarkdownGroup.Layout.fromString(compound.second)?.let { layout = it }
                    attributes["style"] = if (compound.first.lowercase() == "skeleton") compound.second else compound.first
                    attributes["layout"] = compound.second
                    i++
                    continue
                }

                val l = MarkdownGroup.Layout.fromString(cleanPart)
                if (l != null) {
                    layout = l
                    i++
                    continue
                }

                if (!cleanPart.contains(':')) {
                    val s = MarkdownGroup.Style.fromString(cleanPart, attributes)
                    if (s !is MarkdownGroup.Style.Custom || style == MarkdownGroup.Style.Plain) {
                        style = s
                    }
                }
                i++
            }

            if (layout == MarkdownGroup.Layout.Column) {
                val lowerSpec = spec.lowercase()
                if (lowerSpec.startsWith("grid") || lowerSpec.contains(" grid")) layout = MarkdownGroup.Layout.Grid
                else if (lowerSpec.startsWith("row") || lowerSpec.contains(" row") || lowerSpec.contains("+row") || lowerSpec.contains(",row")) layout = MarkdownGroup.Layout.Row
                else if (lowerSpec.startsWith("flow") || lowerSpec.contains(" flow")) layout = MarkdownGroup.Layout.Flow
                else if (lowerSpec.startsWith("auto") || lowerSpec.contains(" auto")) layout = MarkdownGroup.Layout.Auto
                else if (lowerSpec.startsWith("carousel") || lowerSpec.contains(" carousel")) layout = MarkdownGroup.Layout.Carousel
            }

            val frame = GroupFrame(
                layout = layout,
                style = style,
                id = attributes["id"],
                attributes = attributes,
                inHeader = true,
                isStarted = false
            )
            openGroups.push(frame)
            return
        }

        // Handling header lines (when openGroups.peek()?.inHeader == true)
        val top = openGroups.peek()
        if (top != null && top.inHeader) {
            if (trimmed == "---") {
                commitPendingHeader(context)
                return
            }

            val lower = trimmed.lowercase()
            if (lower.startsWith("bg-image:") || lower.startsWith("bg_image:") || lower.startsWith("bgimage:")) {
                val value = unquote(trimmed.substringAfter(':').trim())
                if (value.isNotEmpty()) {
                    top.attributes["bg-image"] = value
                    top.attributes["bgImage"] = value
                }
                return
            }
            if (lower.startsWith("style:")) {
                val s = unquote(trimmed.substringAfter(':').trim())
                top.style = MarkdownGroup.Style.fromString(s, top.attributes)
                top.attributes["style"] = s
                return
            }
            if (lower.startsWith("layout:")) {
                val l = unquote(trimmed.substringAfter(':').trim())
                MarkdownGroup.Layout.fromString(l)?.let { top.layout = it }
                top.attributes["layout"] = l
                return
            }
            if (lower.startsWith("if:")) {
                val expr = unquote(trimmed.substringAfter("if:").trim())
                top.attributes["if"] = expr
                return
            }
            if (lower.startsWith("unless:")) {
                val expr = unquote(trimmed.substringAfter("unless:").trim())
                top.attributes["unless"] = expr
                return
            }
            if (trimmed.contains(':')) {
                val colonIdx = trimmed.indexOf(':')
                if (colonIdx > 0 && !DISALLOWED_HEADER_PREFIXES.any { trimmed.startsWith(it) }) {
                    val key = trimmed.substring(0, colonIdx).trim()
                    if (key.isNotEmpty() && key.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
                        val rawVal = trimmed.substring(colonIdx + 1).trim()
                        val v = unquote(rawVal)
                        top.attributes[key] = v
                        top.attributes[key.lowercase()] = v
                        if (key.equals("id", ignoreCase = true) && top.id == null) {
                            top.id = v
                        }
                        return
                    }
                }
            }
        }
    }

    private fun tryParseSingleLine(spec: String): SingleLineGroup? {
        val trimmed = spec.trim()
        if (trimmed.isEmpty() || trimmed == ":::") return null

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty()) return null

        var layout = MarkdownGroup.Layout.Column
        var style: MarkdownGroup.Style = MarkdownGroup.Style.Plain
        val attributes = mutableMapOf<String, String>()
        var id: String? = null
        var tokenIdx = 0

        val firstToken = tokens[0].trimEnd(':')
        val firstLower = firstToken.lowercase()

        // Pure layouts without a style archetype (e.g. ::: grid (columns: 2), ::: row) are container blocks, not single-line groups
        if (firstLower in setOf("grid", "row", "column", "flow", "carousel", "auto")) {
            return null
        }

        // Check compound archetype (e.g. card+row, card,row, card+skeleton)
        val compound = resolveCompoundArchetype(firstToken)
        if (compound != null) {
            style = if (compound.second.lowercase() == "skeleton") {
                attributes["skeleton"] = "true"
                MarkdownGroup.Style.fromString(compound.first, attributes)
            } else if (compound.first.lowercase() == "skeleton") {
                attributes["skeleton"] = "true"
                MarkdownGroup.Style.fromString(compound.second, attributes)
            } else {
                MarkdownGroup.Style.fromString(compound.first, attributes)
            }
            MarkdownGroup.Layout.fromString(compound.second)?.let { layout = it }
            attributes["style"] = if (compound.first.lowercase() == "skeleton") compound.second else compound.first
            attributes["layout"] = compound.second
            tokenIdx++
        } else if (firstToken.startsWith("{") && firstToken.endsWith("}") && firstToken.length >= 2) {
            val inside = firstToken.substring(1, firstToken.length - 1).trim()
            style = MarkdownGroup.Style.fromString(inside, attributes)
            attributes["style"] = inside
            tokenIdx++
        } else if (isKnownArchetype(firstLower)) {
            style = MarkdownGroup.Style.fromString(firstToken, attributes)
            attributes["style"] = firstToken
            tokenIdx++
        } else {
            // Check if followed by pipe or markdown formatting or colon
            val hasPipe = trimmed.contains('|')
            val hasFormatting = tokens.size > 1 && (
                tokens[1].startsWith("#") ||
                tokens[1].startsWith("*") ||
                tokens[1].startsWith("_") ||
                tokens[1].startsWith("[") ||
                tokens[1].startsWith("!") ||
                tokens[1].startsWith("`") ||
                tokens[1].startsWith("~") ||
                tokens[1].startsWith("{{")
            )
            if (hasPipe || hasFormatting || tokens[0].endsWith(':')) {
                style = MarkdownGroup.Style.fromString(firstToken, attributes)
                attributes["style"] = firstToken
                tokenIdx++
            } else {
                return null
            }
        }

        // Consume optional attributes (if:..., unless:..., id:..., min-cell-width:..., selection:..., trigger:..., etc.)
        while (tokenIdx < tokens.size) {
            val token = tokens[tokenIdx]
            val clean = token.trim('(', ')', ',')
            val lower = clean.lowercase()

            if (lower == "if:") {
                val hadLeadingParen = token.startsWith("(")
                tokenIdx++
                if (tokenIdx < tokens.size) {
                    var rawExpr = tokens[tokenIdx].trim()
                    tokenIdx++
                    if (hadLeadingParen) {
                        while (!rawExpr.endsWith(")") && tokenIdx < tokens.size) {
                            rawExpr += " " + tokens[tokenIdx].trim()
                            tokenIdx++
                        }
                        if (rawExpr.endsWith(")")) {
                            rawExpr = rawExpr.dropLast(1).trim()
                        }
                    } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                        while (tokenIdx < tokens.size && !isNextAttributeToken(tokens[tokenIdx])) {
                            rawExpr += " " + tokens[tokenIdx].trim()
                            tokenIdx++
                        }
                    }
                    attributes["if"] = unquote(rawExpr.trimEnd(','))
                }
            } else if (lower.startsWith("if:")) {
                val hadLeadingParen = token.startsWith("(")
                var rawExpr = token.trimStart('(').substring(3).trim()
                tokenIdx++
                if (hadLeadingParen) {
                    while (!rawExpr.endsWith(")") && tokenIdx < tokens.size) {
                        rawExpr += " " + tokens[tokenIdx].trim()
                        tokenIdx++
                    }
                    if (rawExpr.endsWith(")")) {
                        rawExpr = rawExpr.dropLast(1).trim()
                    }
                } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                    while (tokenIdx < tokens.size && !isNextAttributeToken(tokens[tokenIdx])) {
                        rawExpr += " " + tokens[tokenIdx].trim()
                        tokenIdx++
                    }
                }
                attributes["if"] = unquote(rawExpr.trimEnd(','))
            } else if (lower == "unless:") {
                val hadLeadingParen = token.startsWith("(")
                tokenIdx++
                if (tokenIdx < tokens.size) {
                    var rawExpr = tokens[tokenIdx].trim()
                    tokenIdx++
                    if (hadLeadingParen) {
                        while (!rawExpr.endsWith(")") && tokenIdx < tokens.size) {
                            rawExpr += " " + tokens[tokenIdx].trim()
                            tokenIdx++
                        }
                        if (rawExpr.endsWith(")")) {
                            rawExpr = rawExpr.dropLast(1).trim()
                        }
                    } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                        while (tokenIdx < tokens.size && !isNextAttributeToken(tokens[tokenIdx])) {
                            rawExpr += " " + tokens[tokenIdx].trim()
                            tokenIdx++
                        }
                    }
                    attributes["unless"] = unquote(rawExpr.trimEnd(','))
                }
            } else if (lower.startsWith("unless:")) {
                val hadLeadingParen = token.startsWith("(")
                var rawExpr = token.trimStart('(').substring(7).trim()
                tokenIdx++
                if (hadLeadingParen) {
                    while (!rawExpr.endsWith(")") && tokenIdx < tokens.size) {
                        rawExpr += " " + tokens[tokenIdx].trim()
                        tokenIdx++
                    }
                    if (rawExpr.endsWith(")")) {
                        rawExpr = rawExpr.dropLast(1).trim()
                    }
                } else if (!rawExpr.startsWith("\"") && !rawExpr.startsWith("'")) {
                    while (tokenIdx < tokens.size && !isNextAttributeToken(tokens[tokenIdx])) {
                        rawExpr += " " + tokens[tokenIdx].trim()
                        tokenIdx++
                    }
                }
                attributes["unless"] = unquote(rawExpr.trimEnd(','))
            } else if (lower.startsWith("id:")) {
                id = clean.substring(3).trim().trim('"', '\'')
                tokenIdx++
            } else if (lower.startsWith("min-cell-width:") || lower.startsWith("min-width:")) {
                val colonIdx = clean.indexOf(':')
                val after = clean.substring(colonIdx + 1).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    attributes["min-cell-width"] = after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    attributes["min-cell-width"] = tokens[tokenIdx].trim().trim('"', '\'')
                }
                tokenIdx++
            } else if (lower.startsWith("columns:") || lower.startsWith("columns=")) {
                val sep = if (clean.contains('=')) '=' else ':'
                val after = clean.substringAfter(sep).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    attributes["columns"] = after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    attributes["columns"] = tokens[tokenIdx].trim().trim('"', '\'')
                }
                tokenIdx++
            } else if (lower == "selection:" || lower == "bind:") {
                tokenIdx++
                if (tokenIdx < tokens.size) {
                    attributes["selection"] = tokens[tokenIdx].trim().trim('"', '\'')
                    tokenIdx++
                }
            } else if (lower.startsWith("selection:") || lower.startsWith("bind:")) {
                val colonIdx = clean.indexOf(':')
                val after = clean.substring(colonIdx + 1).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    attributes["selection"] = after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    attributes["selection"] = tokens[tokenIdx].trim().trim('"', '\'')
                }
                tokenIdx++
            } else if (lower == "onselect:" || lower == "on-select:") {
                tokenIdx++
                if (tokenIdx < tokens.size) {
                    val v = tokens[tokenIdx].trim().trim('"', '\'')
                    val existing = attributes["onSelect"]
                    attributes["onSelect"] = if (existing != null) "$existing;$v" else v
                    tokenIdx++
                }
            } else if (lower.startsWith("onselect:") || lower.startsWith("on-select:")) {
                val colonIdx = clean.indexOf(':')
                val after = clean.substring(colonIdx + 1).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    val existing = attributes["onSelect"]
                    attributes["onSelect"] = if (existing != null) "$existing;$after" else after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    val v = tokens[tokenIdx].trim().trim('"', '\'')
                    val existing = attributes["onSelect"]
                    attributes["onSelect"] = if (existing != null) "$existing;$v" else v
                }
                tokenIdx++
            } else if (lower == "trigger:") {
                tokenIdx++
                if (tokenIdx < tokens.size) {
                    val v = tokens[tokenIdx].trim().trim('"', '\'')
                    val existing = attributes["trigger"]
                    attributes["trigger"] = if (existing != null) "$existing;$v" else v
                    tokenIdx++
                }
            } else if (lower.startsWith("trigger:")) {
                val colonIdx = clean.indexOf(':')
                val after = clean.substring(colonIdx + 1).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    val existing = attributes["trigger"]
                    attributes["trigger"] = if (existing != null) "$existing;$after" else after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    val v = tokens[tokenIdx].trim().trim('"', '\'')
                    val existing = attributes["trigger"]
                    attributes["trigger"] = if (existing != null) "$existing;$v" else v
                }
                tokenIdx++
            } else if (lower == "interactive") {
                attributes["interactive"] = "true"
                tokenIdx++
            } else if (lower.startsWith("interactive:")) {
                val v = clean.substringAfter(':').trim().trim('"', '\'')
                attributes["interactive"] = if (v.isEmpty()) "true" else v
                tokenIdx++
            } else if (clean.startsWith("{") && clean.endsWith("}") && clean.length >= 2) {
                val inside = clean.substring(1, clean.length - 1).trim()
                val insideLower = inside.lowercase()
                if (insideLower in setOf("same-color", "same", "monochrome", "mono", "shades")) {
                    attributes["color"] = insideLower
                } else if (insideLower.startsWith("color:") || insideLower.startsWith("palette:")) {
                    attributes["color"] = inside.substringAfter(':').trim().trim('"', '\'')
                } else {
                    style = MarkdownGroup.Style.fromString(inside, attributes)
                    attributes["style"] = inside
                }
                tokenIdx++
            } else if (lower.startsWith("color:") || lower.startsWith("palette:")) {
                val colonIdx = clean.indexOf(':')
                val after = clean.substring(colonIdx + 1).trim().trim('"', '\'')
                if (after.isNotEmpty()) {
                    attributes["color"] = after
                } else if (tokenIdx + 1 < tokens.size) {
                    tokenIdx++
                    attributes["color"] = tokens[tokenIdx].trim().trim('"', '\'')
                }
                tokenIdx++
            } else if (lower.startsWith("style:")) {
                val s = clean.substring(6).trim().trim('"', '\'')
                style = MarkdownGroup.Style.fromString(s, attributes)
                attributes["style"] = s
                tokenIdx++
            } else {
                break
            }
        }

        if (tokenIdx >= tokens.size) {
            return null // No content -> multi-line group
        }

        if (tokens[tokenIdx] == ":") {
            tokenIdx++
            if (tokenIdx >= tokens.size) return null
        }

        // If only 1 token left, check if it's a simple id identifier rather than content
        if (tokenIdx == tokens.size - 1) {
            val lastToken = tokens[tokenIdx]
            val isFormatted = lastToken.startsWith("#") ||
                lastToken.startsWith("*") ||
                lastToken.startsWith("_") ||
                lastToken.startsWith("[") ||
                lastToken.startsWith("!") ||
                lastToken.startsWith("`") ||
                lastToken.startsWith("~") ||
                lastToken.startsWith("{{") ||
                trimmed.contains("|") ||
                tokens[0].endsWith(":")
            val isWordOrSentence = lastToken.contains(" ") || !lastToken.all { it.isLetterOrDigit() || it == '_' || it == '-' }
            if (!isFormatted && !isWordOrSentence && id == null) {
                return null
            }
        }

        // Extract raw content after tokenIdx
        var searchPos = 0
        for (i in 0 until tokenIdx) {
            val token = tokens[i]
            val idx = trimmed.indexOf(token, searchPos)
            if (idx != -1) {
                searchPos = idx + token.length
            }
        }
        var rawContent = trimmed.substring(searchPos).trim()
        if (rawContent.startsWith(":")) {
            rawContent = rawContent.substring(1).trim()
        }
        if (rawContent.isEmpty()) return null

        val elements = splitPipes(rawContent)
        if (elements.isEmpty()) return null

        val frame = GroupFrame(
            layout = layout,
            style = style,
            id = id,
            attributes = attributes,
            inHeader = false,
            isStarted = false
        )
        return SingleLineGroup(frame, elements)
    }

    private fun isKnownArchetype(token: String): Boolean {
        return token in setOf(
            "card", "plain", "positivecard", "negativecard", "neutralcard",
            "card-positive", "card-negative", "card-neutral", "hero", "spacer", "skeleton",
            "chart", "barchart", "horizontalbarchart", "linechart", "areachart",
            "pointchart", "scatterchart", "piechart", "donutchart", "progresschart", "progress",
            "tableview", "list"
        )
    }

    private fun resolveCompoundArchetype(token: String): Pair<String, String>? {
        val sep = when {
            token.contains("+") -> '+'
            token.contains(",") -> ','
            else -> return null
        }
        val parts = token.split(sep).map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2) {
            val validLayouts = setOf("row", "column", "grid", "auto", "flow", "carousel", "skeleton")
            val layoutPart = parts.firstOrNull { p ->
                val base = p.substringBefore('(').trim().lowercase()
                base in validLayouts
            }
            val styleParts = parts.filter { it != layoutPart }
            val styleJoined = if (styleParts.isNotEmpty()) styleParts.joinToString("+") else parts[0]
            if (layoutPart != null) {
                return Pair(styleJoined, layoutPart.substringBefore('(').trim())
            } else if (parts.size >= 2) {
                return Pair(parts[0], parts.last())
            }
        }
        return null
    }

    private fun splitPipes(input: String): List<String> {
        val results = mutableListOf<String>()
        val current = StringBuilder()
        var inBacktick = false
        var bracketDepth = 0
        var parenDepth = 0

        for (ch in input) {
            if (ch == '`') {
                inBacktick = !inBacktick
                current.append(ch)
            } else if (!inBacktick) {
                if (ch == '[') { bracketDepth++; current.append(ch) }
                else if (ch == ']') { if (bracketDepth > 0) bracketDepth--; current.append(ch) }
                else if (ch == '(') { parenDepth++; current.append(ch) }
                else if (ch == ')') { if (parenDepth > 0) parenDepth--; current.append(ch) }
                else if (ch == '|' && bracketDepth == 0 && parenDepth == 0) {
                    val elem = current.toString().trim()
                    if (elem.isNotEmpty()) results.add(elem)
                    current.clear()
                } else {
                    current.append(ch)
                }
            } else {
                current.append(ch)
            }
        }
        val last = current.toString().trim()
        if (last.isNotEmpty()) results.add(last)
        return results
    }

    companion object {
        private val DISALLOWED_HEADER_PREFIXES = listOf(
            "[", "?", "#", ">", "|", "~", "!", "+", "^", "`", "@", "*", "-"
        )
    }

    private fun isHeaderAttribute(trimmed: String): Boolean {
        if (trimmed.isEmpty()) return false
        if (trimmed == "---") return true
        val colonIdx = trimmed.indexOf(':')
        if (colonIdx > 0) {
            if (DISALLOWED_HEADER_PREFIXES.any { trimmed.startsWith(it) }) return false
            val key = trimmed.substring(0, colonIdx).trim()
            return key.isNotEmpty() && key.all { it.isLetterOrDigit() || it == '-' || it == '_' }
        }
        return false
    }

    private fun isNextAttributeToken(token: String): Boolean {
        val t = token.trim()
        if (t.startsWith("{")) return true
        if (t.endsWith(":")) return true
        val lower = t.lowercase()
        val attrPrefixes = listOf(
            "if:", "if=", "(if:", "unless:", "unless=", "(unless:",
            "id:", "id=", "columns:", "columns=", "min-cell-width:", "min-width:",
            "selection:", "bind:", "onselect:", "on-select:", "trigger:",
            "interactive:", "style:", "color:", "palette:", "grid("
        )
        if (attrPrefixes.any { lower.startsWith(it) }) return true
        if (lower in setOf("interactive", "monochrome", "mono", "same-color", "same", "shades")) return true
        return false
    }

    private fun unquote(s: String): String {
        val trimmed = s.trim()
        if (trimmed.length >= 2) {
            if ((trimmed.startsWith('"') && trimmed.endsWith('"')) ||
                (trimmed.startsWith('\'') && trimmed.endsWith('\''))) {
                val quote = trimmed.first()
                val inner = trimmed.substring(1, trimmed.length - 1)
                if (!inner.contains(quote)) {
                    return inner
                }
            }
        }
        return trimmed
    }

    private fun tokenize(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var quoteChar = '"'

        for (ch in input) {
            if ((ch == '"' || ch == '\'') && (!inQuotes || ch == quoteChar)) {
                inQuotes = !inQuotes
                quoteChar = ch
                current.append(ch)
            } else if (ch.isWhitespace() && !inQuotes) {
                if (current.isNotEmpty()) {
                    tokens.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }
}
