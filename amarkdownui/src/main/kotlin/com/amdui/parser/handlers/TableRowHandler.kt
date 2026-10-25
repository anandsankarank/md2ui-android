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
        val cells = line.trim()
            .split('|')
            .drop(1)
            .dropLast(1)
            .map { it.trim() }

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
}
