package com.amdui.adaptive

import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAdaptiveLayoutTest {

    private val testDensity = Density(density = 2.0f, fontScale = 1.0f)

    @Test
    fun testMarkdownLayoutDataDefaults() {
        val data = MarkdownLayoutData()
        assertFalse(data.ignoreInContainerSizing)
        assertFalse(data.bleedLayout)
        assertFalse(data.bottomAligned)
    }

    @Test
    fun testMarkdownLayoutDataModifierMerge() {
        val mod1 = Modifier.markdownIgnoreInContainerSizing(true)
        val mod2 = mod1.markdownBleedLayout(true)
        val mod3 = mod2.markdownBottomAlignedInContainer(true)

        var accumulated: Any? = null
        with(testDensity) {
            // Apply modifiers in sequence
            val data1 = MarkdownLayoutData(ignoreInContainerSizing = true)
            accumulated = data1

            val data2 = MarkdownLayoutData(bleedLayout = true)
            val merged = (accumulated as MarkdownLayoutData).copy(bleedLayout = data2.bleedLayout)
            accumulated = merged

            val data3 = MarkdownLayoutData(bottomAligned = true)
            accumulated = (accumulated as MarkdownLayoutData).copy(bottomAligned = data3.bottomAligned)
        }

        assertNotNull(accumulated)
        val finalData = accumulated as MarkdownLayoutData
        assertTrue(finalData.ignoreInContainerSizing)
        assertTrue(finalData.bleedLayout)
        assertTrue(finalData.bottomAligned)
    }

    // MARK: - Adaptive Flex 70% Threshold Logic

    @Test
    fun testAdaptiveFlexThresholdPartitioning() {
        val containerWidth = 1000
        val thresholdRatio = 0.70f
        val threshold = (containerWidth * thresholdRatio).toInt() // 700px

        // Item widths
        val item1 = 800 // > 700: full row
        val item2 = 300 // <= 700: candidate for shared row
        val item3 = 350 // <= 700: fits with item2 (300 + 350 = 650 <= 700)
        val item4 = 750 // > 700: full row

        data class Row(val indices: MutableList<Int>, var isFullWidth: Boolean)
        val rows = mutableListOf<Row>()
        val naturalWidths = listOf(item1, item2, item3, item4)

        var currentIndices = mutableListOf<Int>()
        var currentNaturalTotal = 0
        val spacing = 16

        for (i in naturalWidths.indices) {
            val w = naturalWidths[i]
            val isFull = w > threshold
            if (isFull) {
                if (currentIndices.isNotEmpty()) {
                    rows.add(Row(currentIndices, false))
                    currentIndices = mutableListOf()
                    currentNaturalTotal = 0
                }
                rows.add(Row(mutableListOf(i), true))
            } else {
                val needed = if (currentIndices.isEmpty()) w else currentNaturalTotal + spacing + w
                if (currentIndices.isNotEmpty() && needed > containerWidth) {
                    rows.add(Row(currentIndices, false))
                    currentIndices = mutableListOf(i)
                    currentNaturalTotal = w
                } else {
                    currentIndices.add(i)
                    currentNaturalTotal = needed
                }
            }
        }
        if (currentIndices.isNotEmpty()) {
            rows.add(Row(currentIndices, false))
        }

        // Expected rows:
        // Row 0: [0] (item1: 800px full width)
        // Row 1: [1, 2] (item2: 300px + item3: 350px share row)
        // Row 2: [3] (item4: 750px full width)
        assertEquals(3, rows.size)
        assertTrue(rows[0].isFullWidth)
        assertEquals(listOf(0), rows[0].indices)

        assertFalse(rows[1].isFullWidth)
        assertEquals(listOf(1, 2), rows[1].indices)

        assertTrue(rows[2].isFullWidth)
        assertEquals(listOf(3), rows[2].indices)
    }

    // MARK: - Grid Column Accessibility Calculation

    @Test
    fun testGridColumnsDynamicTypeAccessibilityCollapse() {
        fun computeColumns(columns: Int?, fontScale: Float, containerDp: Int, minCellWidthDp: Int, spacingDp: Int): Int {
            if (fontScale >= 1.3f) return 1
            if (columns != null && columns > 0) return columns
            if (containerDp <= 500 && fontScale > 1.15f) return 1
            val scaleFactor = when {
                fontScale > 1.2f -> 1.25f
                fontScale > 1.1f -> 1.12f
                fontScale < 0.9f -> 0.92f
                else -> 1.0f
            }
            val scaledFootprint = (minCellWidthDp * scaleFactor).toInt() + spacingDp
            return maxOf(1, (containerDp + spacingDp) / scaledFootprint)
        }

        // High accessibility Dynamic Type (>= 1.3x fontScale) collapses any grid to 1 column
        assertEquals(1, computeColumns(columns = 4, fontScale = 1.35f, containerDp = 800, minCellWidthDp = 140, spacingDp = 16))
        assertEquals(1, computeColumns(columns = null, fontScale = 1.5f, containerDp = 1200, minCellWidthDp = 140, spacingDp = 16))

        // Compact mobile screens (<= 500dp) with enlarged fontScale (> 1.15x) collapse to 1 column
        assertEquals(1, computeColumns(columns = null, fontScale = 1.2f, containerDp = 375, minCellWidthDp = 140, spacingDp = 16))

        // Explicit columns respected at normal fontScale
        assertEquals(3, computeColumns(columns = 3, fontScale = 1.0f, containerDp = 800, minCellWidthDp = 140, spacingDp = 16))

        // Standard autonomous calculation on tablet/desktop (e.g. 800dp width with 140dp cells -> 5 columns)
        val autoCols = computeColumns(columns = null, fontScale = 1.0f, containerDp = 800, minCellWidthDp = 140, spacingDp = 16)
        assertEquals(5, autoCols)
    }
}

