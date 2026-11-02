package com.amdui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * Composition local signaling whether children are being rendered within a flow layout.
 */
val LocalInFlowLayout = compositionLocalOf { false }

/**
 * Flow layout wrapping items across lines when exceeding available width (ADR 005).
 * Used for `::: flow`, chips, badges, and inline actions.
 */
@Composable
fun MarkdownFlowLayout(
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = 8.dp,
    verticalSpacing: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current

    CompositionLocalProvider(LocalInFlowLayout provides true) {
        Layout(
            content = content,
            modifier = modifier
        ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(0, 0) {}
        }

        val containerWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else (360 * density.density).toInt()
        val hSpacingPx = horizontalSpacing.roundToPx()
        val vSpacingPx = verticalSpacing.roundToPx()

        data class ItemPosition(val placeable: Placeable, val x: Int, val row: Int)
        val positioned = mutableListOf<ItemPosition>()
        val rowHeights = mutableListOf<Int>()
        val rowYs = mutableListOf<Int>()

        var curX = 0
        var curY = 0
        var maxRowHeight = 0
        var currentRow = 0
        var maxObservedWidth = 0

        for (measurable in measurables) {
            val placeable = measurable.measure(
                Constraints(
                    minWidth = 0,
                    maxWidth = containerWidth,
                    minHeight = 0,
                    maxHeight = constraints.maxHeight
                )
            )

            if (curX > 0 && curX + placeable.width > containerWidth) {
                // Wrap to next line
                rowHeights.add(maxRowHeight)
                rowYs.add(curY)
                curY += maxRowHeight + vSpacingPx
                curX = 0
                maxRowHeight = 0
                currentRow++
            }

            positioned.add(ItemPosition(placeable, curX, currentRow))
            curX += placeable.width + hSpacingPx
            maxRowHeight = max(maxRowHeight, placeable.height)
            maxObservedWidth = max(maxObservedWidth, curX - hSpacingPx)
        }
        rowHeights.add(maxRowHeight)
        rowYs.add(curY)

        val totalHeight = curY + maxRowHeight
        val finalWidth = if (constraints.hasBoundedWidth) containerWidth else maxObservedWidth

        layout(finalWidth, totalHeight) {
            for (item in positioned) {
                val rHeight = rowHeights[item.row]
                val rY = rowYs[item.row]
                val yOffset = rY + (rHeight - item.placeable.height) / 2
                item.placeable.placeRelative(item.x, yOffset)
            }
        }
    }
}
}
