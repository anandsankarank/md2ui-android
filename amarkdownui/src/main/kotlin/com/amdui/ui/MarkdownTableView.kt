package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownTag
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownTheme

/**
 * CompositionLocal to configure the minimum single-line character count threshold
 * for a table column to qualify for horizontal layout without wrapping (default: 10f).
 */
val LocalMarkdownTableMinChars = compositionLocalOf { 10f }

/**
 * CompositionLocal to configure horizontal cell padding for table cells (default: 8.dp).
 */
val LocalMarkdownTableCellPadding = compositionLocalOf { 8.dp }

/**
 * Modifier that decorates an adaptive card container for compact mobile viewports.
 * Can be used or overridden to customize card surface, borders, corners, and padding.
 */
fun Modifier.markdownAdaptiveTableCard(
    theme: MarkdownTheme,
    shape: Shape = RoundedCornerShape(theme.dimensions.cardCornerRadius)
): Modifier = this
    .fillMaxWidth()
    .clip(shape)
    .background(theme.colors.surfaceVariant.copy(alpha = 0.35f))
    .border(1.dp, theme.colors.border.copy(alpha = 0.5f), shape)
    .padding(14.dp)

/**
 * Modifier that decorates the adaptive category column badge.
 */
fun Modifier.markdownAdaptiveTableBadge(
    theme: MarkdownTheme,
    shape: Shape = RoundedCornerShape(4.dp)
): Modifier = this
    .clip(shape)
    .background(theme.colors.primary.copy(alpha = 0.12f))
    .padding(horizontal = 6.dp, vertical = 2.dp)

/**
 * Calculates statistical 70th-percentile (P70) length for each column and derives proportional weights.
 * Applies a prose wrapping damping curve for columns exceeding 40 characters so multi-line prose
 * wraps naturally without starving adjacent columns.
 */
fun calculateAdaptiveColumnWeights(
    headers: List<String>,
    rows: List<List<String>>,
    numCols: Int
): List<Float> {
    if (numCols <= 0) return emptyList()
    val minCharFloor = 8f
    val proseWrapCap = 40f

    val columnMetrics = (0 until numCols).map { c ->
        val headerText = headers.getOrNull(c)?.trim() ?: ""
        val headerLen = headerText.length.toFloat()

        val lengths = mutableListOf<Float>()
        for (row in rows) {
            val cellText = row.getOrNull(c)?.trim() ?: ""
            if (cellText.isNotEmpty()) {
                lengths.add(cellText.length.toFloat())
            }
        }

        // Calculate 70th Percentile (P70)
        var p70 = headerLen
        if (lengths.isNotEmpty()) {
            lengths.sort()
            val p70Index = minOf((lengths.size * 0.70).toInt(), lengths.size - 1)
            p70 = lengths[p70Index]
        }

        var effectiveMetric = maxOf(headerLen, p70, minCharFloor)

        // Prose wrapping damping: long sentences wrap across multiple lines in a table,
        // so compress metrics beyond proseWrapCap to avoid starving other columns.
        if (effectiveMetric > proseWrapCap) {
            effectiveMetric = proseWrapCap + (kotlin.math.sqrt((effectiveMetric - proseWrapCap).toDouble()).toFloat() * 2f)
        }

        effectiveMetric
    }

    val total = columnMetrics.sum()
    return if (total > 0f) {
        columnMetrics.map { it / total }
    } else {
        List(numCols) { 1f / numCols }
    }
}

/**
 * Native Adaptive Table Composable (ADR 015):
 * Automatically evaluates whether every column can display at least 10 characters
 * on a single line under its Dynamic Type weighted allocation.
 * If yes -> displays multi-column TableView with mode-weighted columns.
 * If no  -> reflows to vertical Card stack for compact readability.
 */
@Composable
fun MarkdownTableView(
    headers: List<String>,
    alignments: List<MarkdownTag.TableAlignment>,
    rows: List<List<String>>,
    variables: Map<String, com.amdui.entity.MarkdownVariable> = emptyMap(),
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    val density = LocalDensity.current
    val minChars = LocalMarkdownTableMinChars.current
    val hPadding = LocalMarkdownTableCellPadding.current
    val numCols = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (numCols == 0) return

    val columnWeights = remember(headers, rows, numCols) {
        calculateAdaptiveColumnWeights(headers, rows, numCols)
    }

    // Dynamic Type measurement: measure pixel width of '0' under the current body font scale
    val textMeasurer = rememberTextMeasurer()
    val charWidthPx = remember(density) {
        try {
            val layout = textMeasurer.measure("0", style = TextStyle(fontSize = 13.sp))
            maxOf(layout.size.width.toFloat(), with(density) { 7.5.dp.toPx() })
        } catch (_: Exception) {
            with(density) { 8.dp.toPx() }
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val containerWidthPx = with(density) { maxWidth.toPx() }
        val cellPaddingPx = with(density) { (hPadding * 2).toPx() }

        // Feasibility: Check if ANY column has fewer than minChars single-line characters without wrapping
        val isFeasible = remember(containerWidthPx, columnWeights, charWidthPx, minChars, cellPaddingPx) {
            if (containerWidthPx <= 0f || columnWeights.isEmpty()) {
                true
            } else {
                columnWeights.all { weight ->
                    val allocatedColWidth = containerWidthPx * weight
                    val usableWidth = allocatedColWidth - cellPaddingPx
                    val visibleChars = usableWidth / charWidthPx
                    visibleChars >= minChars
                }
            }
        }

        val isCompact = !isFeasible

        if (isCompact) {
            // Adaptive Compact Card Stack for Mobile
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rows.forEach { row ->
                    Box(
                        modifier = Modifier.markdownAdaptiveTableCard(theme)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            // Primary Identifier Header
                            if (row.isNotEmpty() && headers.isNotEmpty()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier.markdownAdaptiveTableBadge(theme)
                                    ) {
                                        MarkdownTextView(
                                            text = resolveInterpolation(headers.first(), variables).uppercase(),
                                            variables = variables,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 10.sp,
                                            color = theme.colors.primary
                                        )
                                    }
                                    MarkdownTextView(
                                        text = row.first(),
                                        variables = variables,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp,
                                        color = theme.colors.onSurface
                                    )
                                }
                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    color = theme.colors.border.copy(alpha = 0.5f)
                                )
                            }

                            // Key-Value data fields
                            for (col in 1 until numCols) {
                                val header = headers.getOrNull(col) ?: ""
                                val cellText = row.getOrNull(col) ?: "—"
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    MarkdownTextView(
                                        text = resolveInterpolation(header, variables).uppercase(),
                                        variables = variables,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = theme.colors.onSurfaceSecondary
                                    )
                                    MarkdownTextView(
                                        text = cellText,
                                        variables = variables,
                                        fontSize = 13.sp,
                                        color = theme.colors.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Traditional Multi-Column Table View with Mode-Weighted Proportions
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, theme.colors.border, RoundedCornerShape(8.dp))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Header Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(theme.colors.surfaceVariant)
                            .padding(vertical = 10.dp, horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (i in 0 until numCols) {
                            val headerText = headers.getOrNull(i) ?: ""
                            val weight = columnWeights.getOrElse(i) { 1.0f }
                            val alignment = alignments.getOrNull(i) ?: MarkdownTag.TableAlignment.Left
                            val textAlign = when (alignment) {
                                MarkdownTag.TableAlignment.Center -> TextAlign.Center
                                MarkdownTag.TableAlignment.Right -> TextAlign.End
                                else -> TextAlign.Start
                            }

                            MarkdownTextView(
                                text = headerText,
                                variables = variables,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                textAlign = textAlign,
                                modifier = Modifier
                                    .weight(weight, fill = true)
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = theme.colors.border, thickness = 1.dp)

                    // Data Rows
                    rows.forEachIndexed { rowIndex, row ->
                        val bg = if (rowIndex % 2 == 1) theme.colors.surfaceVariant.copy(alpha = 0.45f) else theme.colors.surface
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(bg)
                                .padding(vertical = 9.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (colIndex in 0 until numCols) {
                                val cellText = row.getOrNull(colIndex) ?: ""
                                val weight = columnWeights.getOrElse(colIndex) { 1.0f }
                                val alignment = alignments.getOrNull(colIndex) ?: MarkdownTag.TableAlignment.Left
                                val textAlign = when (alignment) {
                                    MarkdownTag.TableAlignment.Center -> TextAlign.Center
                                    MarkdownTag.TableAlignment.Right -> TextAlign.End
                                    else -> TextAlign.Start
                                }

                                MarkdownTextView(
                                    text = cellText,
                                    variables = variables,
                                    fontSize = 13.sp,
                                    textAlign = textAlign,
                                    modifier = Modifier
                                        .weight(weight, fill = true)
                                        .padding(horizontal = 4.dp)
                                )
                            }
                        }

                        if (rowIndex < rows.size - 1) {
                            HorizontalDivider(color = theme.colors.border.copy(alpha = 0.5f), thickness = 0.5.dp)
                        }
                    }
                }
            }
        }
    }
}
