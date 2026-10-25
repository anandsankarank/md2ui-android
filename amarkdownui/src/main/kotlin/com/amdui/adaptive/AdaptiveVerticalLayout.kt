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
 * Vertical container layout for cards, columns, and document roots (ADR 002).
 * Distinguishes content-driven children (paragraphs, forms), container-following children
 * (dividers, tables), and full-bleed children (hero banners).
 */
@Composable
fun AdaptiveVerticalLayout(
    modifier: Modifier = Modifier,
    spacing: Dp = 16.dp,
    maxContainerWidth: Dp? = null,
    minContainerWidth: Dp? = null,
    isFullWidth: Boolean = false,
    isFullHeight: Boolean = false,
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

        val availableWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else (360 * density.density).toInt()
        val spacingPx = spacing.roundToPx()
        val maxCapPx = maxContainerWidth?.roundToPx()
        val minCapPx = minContainerWidth?.roundToPx()

        // Step 1: Compute resolved inner width unless full width is forced
        val resolvedInnerWidth: Int = if (isFullWidth) {
            availableWidth
        } else {
            var maxContentWidth = 0
            for (measurable in measurables) {
                val data = measurable.parentData as? MarkdownLayoutData
                if (data?.ignoreInContainerSizing == true || data?.bleedLayout == true) {
                    continue
                }
                val intrinsicWidth = try {
                    measurable.maxIntrinsicWidth(availableWidth)
                } catch (_: Exception) {
                    availableWidth
                }
                if (intrinsicWidth > 0) {
                    maxContentWidth = max(maxContentWidth, intrinsicWidth)
                }
            }

            var target = if (maxContentWidth > 0) {
                min(availableWidth, maxContentWidth)
            } else {
                min(availableWidth, (540 * density.density).toInt())
            }

            if (maxCapPx != null && maxCapPx > 0) {
                target = min(target, maxCapPx)
            }
            if (minCapPx != null && minCapPx > 0) {
                target = max(target, min(minCapPx, availableWidth))
            }
            target
        }

        // Step 2: Measure children
        val placeables = mutableListOf<Placeable>()
        var totalNeededHeight = 0

        for (measurable in measurables) {
            val data = measurable.parentData as? MarkdownLayoutData
            val isBleed = data?.bleedLayout == true
            val offerWidth = if (isFullWidth || isBleed) availableWidth else resolvedInnerWidth

            val childConstraints = Constraints(
                minWidth = 0,
                maxWidth = offerWidth,
                minHeight = 0,
                maxHeight = constraints.maxHeight
            )
            val placeable = measurable.measure(childConstraints)
            placeables.add(placeable)
            totalNeededHeight += placeable.height
        }

        if (placeables.size > 1) {
            totalNeededHeight += spacingPx * (placeables.size - 1)
        }

        val finalWidth = if (isFullWidth) availableWidth else resolvedInnerWidth
        val finalHeight = if (isFullHeight && constraints.maxHeight != Constraints.Infinity) {
            max(totalNeededHeight, constraints.maxHeight)
        } else {
            totalNeededHeight
        }

        val hasSlack = finalHeight > totalNeededHeight + 1
        val lastIsBottomAligned = (measurables.lastOrNull()?.parentData as? MarkdownLayoutData)?.bottomAligned == true

        // Step 3: Placement
        layout(finalWidth, finalHeight) {
            var curY = 0
            for (i in placeables.indices) {
                val placeable = placeables[i]
                val isPinned = lastIsBottomAligned && hasSlack && (i == placeables.size - 1)
                val y = if (isPinned) finalHeight - placeable.height else curY

                // Center or align leading
                val x = 0
                placeable.placeRelative(x, y)
                curY += placeable.height + spacingPx
            }
        }
    }
}
