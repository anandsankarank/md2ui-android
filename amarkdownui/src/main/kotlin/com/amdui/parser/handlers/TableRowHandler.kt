package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownImplicitCloseHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext

/**
 * Handles pipe tables (`| A | B |`). Priority: 14.
 */
class TableRowHandler : MarkdownLineHandler, MarkdownImplicitCloseHandler {
    override val priority: Int = 14

    private var inTable = false
    private var headerProcessed = false
    private var activeTableTag: MarkdownTag.Table? = null
    private var pendingHeaders = listOf<String>()

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("|") && trimmed.endsWith("|") && trimmed.length > 2
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()
        val allCells = splitCells(trimmed)
        val cells = if (allCells.size >= 2 && trimmed.startsWith("|") && trimmed.endsWith("|")) {
            allCells.drop(1).dropLast(1)
        } else {
            allCells
        }

        if (!inTable) {
            inTable = true
            headerProcessed = false
            pendingHeaders = cells
            return
        }

        // Second line: delimiter row | --- | :---: | ---: |
        if (inTable && !headerProcessed) {
            val isDelimiter = cells.all { it.contains("-") }
            if (isDelimiter) {
                val alignments = cells.map { cell ->
                    val hasLeading = cell.startsWith(":")
                    val hasTrailing = cell.endsWith(":")
                    when {
                        hasLeading && hasTrailing -> MarkdownTag.TableAlignment.Center
                        hasTrailing -> MarkdownTag.TableAlignment.Right
                        else -> MarkdownTag.TableAlignment.Left
                    }
                }
                headerProcessed = true
                val tableTag = MarkdownTag.Table(pendingHeaders, alignments)
                activeTableTag = tableTag
                context.startElement(tableTag)
                return
            }
        }

        // Table body row
        if (inTable && headerProcessed) {
            val rowTag = MarkdownTag.TableRow(cells)
            context.startElement(rowTag)
            context.endElement(rowTag)
        }
    }

    override fun close(context: MarkdownParserContext) {
        if (inTable && activeTableTag != null) {
            context.endElement(activeTableTag!!)
        }
        inTable = false
        headerProcessed = false
        activeTableTag = null
        pendingHeaders = emptyList()
    }

    companion object {
        fun splitCells(rowStr: String): List<String> {
            val cells = mutableListOf<String>()
            var current = StringBuilder()
            var inCode = false
            var codeTickCount = 0
            var escaped = false
            var braceDepth = 0

            var i = 0
            while (i < rowStr.length) {
                val ch = rowStr[i]

                if (escaped) {
                    current.append(if (ch == '|') '|' else "\\$ch")
                    escaped = false
                    i++
                    continue
                }

                if (ch == '\\') {
                    escaped = true
                    i++
                    continue
                }

                // Track interpolation braces {{ ... }}
                if (!inCode && ch == '{' && i + 1 < rowStr.length && rowStr[i + 1] == '{') {
                    braceDepth++
                    current.append("{{")
                    i += 2
                    continue
                }
                if (!inCode && ch == '}' && i + 1 < rowStr.length && rowStr[i + 1] == '}' && braceDepth > 0) {
                    braceDepth--
                    current.append("}}")
                    i += 2
                    continue
                }

                // Track code ticks
                if (braceDepth == 0 && ch == '`') {
                    var count = 1
                    while (i + count < rowStr.length && rowStr[i + count] == '`') {
                        count++
                    }
                    for (k in 0 until count) current.append('`')
                    if (!inCode) {
                        inCode = true
                        codeTickCount = count
                    } else if (codeTickCount == count) {
                        inCode = false
                        codeTickCount = 0
                    }
                    i += count
                    continue
                }

                // Delimiter pipe
                if (ch == '|' && !inCode && braceDepth == 0) {
                    cells.add(current.toString().trim())
                    current = StringBuilder()
                    i++
                    continue
                }

                current.append(ch)
                i++
            }

            if (escaped) current.append('\\')
            cells.add(current.toString().trim())
            return cells
        }
    }
}
