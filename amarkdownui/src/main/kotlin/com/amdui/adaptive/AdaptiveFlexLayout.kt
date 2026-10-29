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
 * Adaptive flex layout that partitions subviews into rows based on a 70% threshold (ADR 004).
 * Items > 70% container width take a full row. Multiple items <= 70% share a row and flex-grow (Option B).
 * Solo items <= 70% hug their intrinsic content width.
 */
@Composable
fun AdaptiveFlexLayout(
    modifier: Modifier = Modifier,
    spacing: Dp = 16.dp,
    thresholdRatio: Float = 0.70f,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current

    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(0, 0) {}
        }

        val containerWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else (360 * density.density).toInt()
        val spacingPx = spacing.roundToPx()
        val threshold = (containerWidth * thresholdRatio).toInt()

        // Step 1: Measure natural intrinsic widths
        val naturalWidths = IntArray(measurables.size) { i ->
            val intrinsic = measurables[i].maxIntrinsicWidth(containerWidth)
            if (intrinsic <= 0) measurables[i].maxIntrinsicWidth(containerWidth) else intrinsic
        }

        // Step 2: Partition into rows
        data class Row(val indices: MutableList<Int>, var isFullWidth: Boolean)
        val rawRows = mutableListOf<Row>()
        var currentIndices = mutableListOf<Int>()
        var currentNaturalTotal = 0

        for (i in measurables.indices) {
            val w = naturalWidths[i]
            val isFull = w > threshold
            if (isFull) {
                if (currentIndices.isNotEmpty()) {
                    rawRows.add(Row(currentIndices, false))
                    currentIndices = mutableListOf()
                    currentNaturalTotal = 0
                }
                rawRows.add(Row(mutableListOf(i), true))
            } else {
                val neededSpacing = if (currentIndices.isEmpty()) 0 else spacingPx
                if (currentIndices.isNotEmpty() && (currentNaturalTotal + neededSpacing + w > containerWidth)) {
                    rawRows.add(Row(currentIndices, false))
                    currentIndices = mutableListOf(i)
                    currentNaturalTotal = w
                } else {
                    currentIndices.add(i)
                    currentNaturalTotal += neededSpacing + w
                }
            }
        }
        if (currentIndices.isNotEmpty()) {
            rawRows.add(Row(currentIndices, false))
        }

        // Step 3: Measure and allocate widths (Option B Flex-Grow)
        val placeables = arrayOfNulls<Placeable>(measurables.size)
        val placementsX = IntArray(measurables.size)
        val placementsY = IntArray(measurables.size)

        var curY = 0
        for (row in rawRows) {
            if (row.isFullWidth) {
                val idx = row.indices[0]
                val placeable = measurables[idx].measure(
                    Constraints(
                        minWidth = containerWidth,
                        maxWidth = containerWidth,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity
                    )
                )
                placeables[idx] = placeable
                placementsX[idx] = 0
                placementsY[idx] = curY
                curY += placeable.height + spacingPx
            } else if (row.indices.size > 1) {
                // Option B: Multiple items share the row and flex-grow to fill width evenly
                val count = row.indices.size
                val totalGaps = spacingPx * (count - 1)
                val available = max(0, containerWidth - totalGaps)
                val baseItemWidth = available / count

                var maxRowH = 0
                val rowPlaceables = mutableListOf<Placeable>()
                for (j in 0 until count) {
                    val idx = row.indices[j]
                    val itemW = if (j == count - 1) containerWidth - (baseItemWidth + spacingPx) * (count - 1) else baseItemWidth
                    val intrinsicH = measurables[idx].maxIntrinsicHeight(itemW)
                    maxRowH = max(maxRowH, intrinsicH)
                }

                for (j in 0 until count) {
                    val idx = row.indices[j]
                    val itemW = if (j == count - 1) containerWidth - (baseItemWidth + spacingPx) * (count - 1) else baseItemWidth
                    val placeable = measurables[idx].measure(
                        Constraints(
                            minWidth = itemW,
                            maxWidth = itemW,
                            minHeight = maxRowH,
                            maxHeight = Constraints.Infinity
                        )
                    )
                    rowPlaceables.add(placeable)
                    placeables[idx] = placeable
                    maxRowH = max(maxRowH, placeable.height)
                }
                val rowHeight = maxRowH

                var curX = 0
                for (j in 0 until count) {
                    val idx = row.indices[j]
                    placementsX[idx] = curX
                    placementsY[idx] = curY
                    curX += placeables[idx]!!.width + spacingPx
                }
                curY += rowHeight + spacingPx
            } else {
                // Solo item <= 70%: Hugs intrinsic width!
                val idx = row.indices[0]
                val soloWidth = min(naturalWidths[idx], containerWidth)
                val placeable = measurables[idx].measure(
                    Constraints(
                        minWidth = 0,
                        maxWidth = soloWidth,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity
                    )
                )
                placeables[idx] = placeable
                placementsX[idx] = 0
                placementsY[idx] = curY
                curY += placeable.height + spacingPx
            }
        }

        val totalHeight = max(0, curY - (if (rawRows.isNotEmpty()) spacingPx else 0))

        layout(containerWidth, totalHeight) {
            for (i in measurables.indices) {
                placeables[i]?.placeRelative(placementsX[i], placementsY[i])
            }
        }
    }
}
