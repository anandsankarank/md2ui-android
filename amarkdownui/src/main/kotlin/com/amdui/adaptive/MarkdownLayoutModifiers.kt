package com.amdui.adaptive

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ParentDataModifier
import androidx.compose.ui.unit.Density

/**
 * Layout data attached to subviews inside Adaptive layouts.
 */
data class MarkdownLayoutData(
    val ignoreInContainerSizing: Boolean = false,
    val bleedLayout: Boolean = false,
    val bottomAligned: Boolean = false
)

private class MarkdownLayoutDataModifier(
    private val data: MarkdownLayoutData
) : ParentDataModifier {
    override fun Density.modifyParentData(parentData: Any?): Any {
        val existing = parentData as? MarkdownLayoutData ?: MarkdownLayoutData()
        return existing.copy(
            ignoreInContainerSizing = data.ignoreInContainerSizing || existing.ignoreInContainerSizing,
            bleedLayout = data.bleedLayout || existing.bleedLayout,
            bottomAligned = data.bottomAligned || existing.bottomAligned
        )
    }
}

/**
 * Marks this view as ignored during parent container width calculation.
 * Container-following elements (such as standard dividers and tables) fit the resolved
 * content width rather than dictating the container width.
 */
fun Modifier.markdownIgnoreInContainerSizing(ignore: Boolean = true): Modifier =
    this.then(MarkdownLayoutDataModifier(MarkdownLayoutData(ignoreInContainerSizing = ignore)))

/**
 * Marks this view as full-bleed within an adaptive vertical layout so that it spans edge-to-edge.
 */
fun Modifier.markdownBleedLayout(bleed: Boolean = true): Modifier =
    this.then(MarkdownLayoutDataModifier(MarkdownLayoutData(bleedLayout = bleed)))

/**
 * Marks this view to be pinned to the bottom of its enclosing adaptive vertical layout
 * when that layout has leftover height.
 */
fun Modifier.markdownBottomAlignedInContainer(bottomAligned: Boolean = true): Modifier =
    this.then(MarkdownLayoutDataModifier(MarkdownLayoutData(bottomAligned = bottomAligned)))
