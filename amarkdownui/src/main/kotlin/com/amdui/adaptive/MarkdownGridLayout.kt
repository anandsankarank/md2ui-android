package com.amdui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/**
 * Grid layout with autonomous column calculation, compact 2-column mobile adaptation,
 * accessibility Dynamic Type collapse, and equal row heights (ADR 003).
 */
@Composable
fun MarkdownGridLayout(
    modifier: Modifier = Modifier,
    columns: Int? = null,
    spacing: Dp = 16.dp,
    minCellWidth: Dp = 140.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val fontScale = density.fontScale

    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(0, 0) {}
        }

        val containerWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else (360 * density.density).toInt()
        val spacingPx = spacing.roundToPx()
        val minCellPx = minCellWidth.roundToPx()
        val containerDp = (containerWidth / density.density).dp

        // Effective column count calculation
        val effectiveColumns: Int = if (fontScale >= 1.3f) {
            1
        } else if (columns != null && columns > 0) {
            columns
        } else if (containerDp <= 500.dp && fontScale > 1.15f) {
            // Solution 2: On compact mobile screens, collapse to 1 column at enlarged font scales
            1
        } else if (containerWidth > 0) {
            val scaleFactor = when {
                fontScale > 1.2f -> 1.25f
                fontScale > 1.1f -> 1.12f
                fontScale < 0.9f -> 0.92f
                else -> 1.0f
            }
            val scaledItemFootprint = (minCellPx * scaleFactor).toInt() + spacingPx
            max(1, (containerWidth + spacingPx) / scaledItemFootprint)
        } else {
            2
        }

        val activeMeasurables = measurables.filter { it.maxIntrinsicHeight(containerWidth) > 0 || it.maxIntrinsicWidth(1000) > 0 }
        val finalMeasurables = if (activeMeasurables.isEmpty()) measurables else activeMeasurables
        val cols = max(1, min(effectiveColumns, finalMeasurables.size))
        val cellWidth = max(0, (containerWidth - (cols - 1) * spacingPx) / cols)
        val numRows = (finalMeasurables.size + cols - 1) / cols

        // Measure items row by row to equalize row heights
        val rowHeights = IntArray(numRows)
        val placeables = arrayOfNulls<Placeable>(finalMeasurables.size)

        for (row in 0 until numRows) {
            var maxRowH = 0
            // Pass 1: Compute maximum intrinsic height for this row
            for (col in 0 until cols) {
                val index = row * cols + col
                if (index < finalMeasurables.size) {
                    val intrinsicH = finalMeasurables[index].maxIntrinsicHeight(cellWidth)
                    maxRowH = max(maxRowH, intrinsicH)
                }
            }

            // Pass 2: Measure each cell with minHeight = maxRowH so all cells in the row match height
            for (col in 0 until cols) {
                val index = row * cols + col
                if (index < finalMeasurables.size) {
                    val childConstraints = Constraints(
                        minWidth = cellWidth,
                        maxWidth = cellWidth,
                        minHeight = maxRowH,
                        maxHeight = Constraints.Infinity
                    )
                    val placeable = finalMeasurables[index].measure(childConstraints)
                    placeables[index] = placeable
                    maxRowH = max(maxRowH, placeable.height)
                }
            }
            rowHeights[row] = maxRowH
        }

        var totalHeight = rowHeights.sum()
        if (numRows > 1) {
            totalHeight += spacingPx * (numRows - 1)
        }

        layout(containerWidth, totalHeight) {
            var rowY = 0
            for (row in 0 until numRows) {
                val rHeight = rowHeights[row]
                for (col in 0 until cols) {
                    val index = row * cols + col
                    if (index < finalMeasurables.size) {
                        val placeable = placeables[index]
                        val x = col * (cellWidth + spacingPx)
                        placeable?.placeRelative(x, rowY)
                    }
                }
                rowY += rHeight + spacingPx
            }
        }
    }
}
