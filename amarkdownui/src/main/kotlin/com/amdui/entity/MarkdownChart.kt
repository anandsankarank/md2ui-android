package com.amdui.entity

import java.util.UUID

enum class MarkdownChartType {
    Bar,
    HorizontalBar,
    Line,
    Area,
    Point,
    Pie,
    Progress
}

enum class MarkdownChartColorMode {
    Standard,
    SameColor,
    Monochrome
}

data class MarkdownChartPoint(
    val id: String = UUID.randomUUID().toString(),
    val x: String,
    val y: Double,
    val total: Double = 100.0
)

data class MarkdownChartSeries(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val points: List<MarkdownChartPoint>
)

data class MarkdownChartData(
    val id: String = UUID.randomUUID().toString(),
    val type: MarkdownChartType,
    val colorMode: MarkdownChartColorMode = MarkdownChartColorMode.Standard,
    val xLabel: String = "",
    val series: List<MarkdownChartSeries> = emptyList(),
    val rawHeaders: List<String> = emptyList(),
    val rawRows: List<List<String>> = emptyList(),
    val rawAlignments: List<MarkdownTag.TableAlignment> = emptyList(),
    val selectionVariable: String? = null,
    val triggers: List<String> = emptyList(),
    val isInteractive: Boolean = false
)

object MarkdownChartParser {

    /**
     * Cleans and extracts a numeric value from string content, supporting:
     * - Currency symbols: "$45,000", "€120.50", "£99"
     * - Percentages: "45%", "12.5%"
     * - Thousand separators: "1,200,000"
     * - Multipliers: "1.2k" (1,200), "3.5M" (3,500,000), "10B"
     * - Negative signs: "-18.4", "(50)"
     * - Latency/units: "24ms"
     */
    fun cleanNumber(text: String): Double? {
        var str = text.trim()
        if (str.isEmpty()) return null

        var isNegative = false
        if (str.startsWith("(") && str.endsWith(")")) {
            isNegative = true
            str = str.substring(1, str.length - 1).trim()
        } else if (str.startsWith("-")) {
            isNegative = true
            str = str.substring(1).trim()
        } else if (str.startsWith("+")) {
            str = str.substring(1).trim()
        }

        var multiplier = 1.0
        val lower = str.lowercase()
        when {
            lower.endsWith("k") -> {
                multiplier = 1_000.0
                str = str.dropLast(1).trim()
            }
            lower.endsWith("m") -> {
                multiplier = 1_000_000.0
                str = str.dropLast(1).trim()
            }
            lower.endsWith("b") -> {
                multiplier = 1_000_000_000.0
                str = str.dropLast(1).trim()
            }
            lower.endsWith("ms") -> {
                multiplier = 1.0
                str = str.dropLast(2).trim()
            }
            lower.endsWith("%") -> {
                multiplier = 1.0
                str = str.dropLast(1).trim()
            }
        }

        // Remove currency symbols, commas, percent signs, and spaces
        val filtered = str.filter { it.isDigit() || it == '.' }
        if (filtered.isEmpty()) return null

        val num = filtered.toDoubleOrNull() ?: return null
        val result = num * multiplier
        return if (isNegative) -result else result
    }

    /**
     * Converts tabular headers and rows into structured [MarkdownChartData].
     * Column 0 is treated as the X-axis category dimension.
     * Columns 1 through N are evaluated; any column containing numeric values is extracted as a series.
     */
    fun buildChartData(
        type: MarkdownChartType,
        colorMode: MarkdownChartColorMode = MarkdownChartColorMode.Standard,
        headers: List<String>,
        rows: List<List<String>>,
        alignments: List<MarkdownTag.TableAlignment> = emptyList(),
        selectionVariable: String? = null,
        triggers: List<String> = emptyList(),
        isInteractive: Boolean = false
    ): MarkdownChartData? {
        if (headers.isEmpty() || rows.isEmpty()) return null

        val headerStrings = headers.map { it.trim() }
        val xLabel = headerStrings.firstOrNull() ?: "Category"

        val seriesList = mutableListOf<MarkdownChartSeries>()

        if (type == MarkdownChartType.Progress) {
            val points = mutableListOf<MarkdownChartPoint>()
            val seriesName = if (headerStrings.size > 1) headerStrings[1] else "Progress"
            for (row in rows) {
                if (row.size < 2) continue
                val xVal = if (row.isNotEmpty()) row[0].trim() else ""
                val currentStr = if (row.size > 1) row[1].trim() else ""
                var currentVal = cleanNumber(currentStr) ?: 0.0

                var totalVal = 100.0
                if (row.size >= 3) {
                    val totalStr = row[2].trim()
                    val parsedTotal = cleanNumber(totalStr)
                    if (parsedTotal != null && parsedTotal > 0) {
                        totalVal = parsedTotal
                    }
                } else if (currentVal > 0 && currentVal <= 1.0 && currentStr.startsWith("0.")) {
                    currentVal *= 100.0
                }
                points.add(MarkdownChartPoint(x = xVal, y = currentVal, total = totalVal))
            }
            if (points.isNotEmpty()) {
                seriesList.add(MarkdownChartSeries(name = seriesName, points = points))
            }
        } else {
            // Inspect columns 1 until headers.size
            for (colIdx in 1 until headers.size) {
                val seriesName = headerStrings[colIdx]
                val points = mutableListOf<MarkdownChartPoint>()
                var hasValidNumber = false

                for (row in rows) {
                    if (colIdx >= row.size) continue
                    val xVal = if (row.isNotEmpty()) row[0].trim() else ""
                    val cellStr = row[colIdx].trim()

                    val num = cleanNumber(cellStr)
                    if (num != null) {
                        points.add(MarkdownChartPoint(x = xVal, y = num))
                        hasValidNumber = true
                    } else {
                        points.add(MarkdownChartPoint(x = xVal, y = 0.0))
                    }
                }

                if (hasValidNumber) {
                    seriesList.add(MarkdownChartSeries(name = seriesName, points = points))
                }
            }
        }

        if (seriesList.isEmpty()) return null

        val effectiveInteractive = isInteractive || selectionVariable != null || triggers.isNotEmpty()

        return MarkdownChartData(
            type = type,
            colorMode = colorMode,
            xLabel = xLabel,
            series = seriesList,
            rawHeaders = headers,
            rawRows = rows,
            rawAlignments = alignments,
            selectionVariable = selectionVariable,
            triggers = triggers,
            isInteractive = effectiveInteractive
        )
    }
}
