package com.amdui.parser

import com.amdui.entity.MarkdownChartType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownMetricDelta
import com.amdui.style.MarkdownColors
import com.amdui.style.MarkdownDimensions
import com.amdui.style.MarkdownTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownMetricAndStyleTest {

    // MARK: - Metric Delta KPI Indicator Parsing

    @Test
    fun testPositiveMetricDeltaParsing() {
        val (numeral, delta) = MarkdownMetricDelta.parse("### $128,450 {+14.2%}")
        assertEquals("### $128,450", numeral)
        assertNotNull(delta)
        assertEquals("+14.2%", delta!!.deltaText)
        assertEquals("↑", delta.arrow)
        assertEquals(MarkdownMetricDelta.Polarity.Positive, delta.polarity)
        assertEquals("Increased by +14.2%", delta.accessibilityLabel)
    }

    @Test
    fun testNegativeMetricDeltaParsing() {
        val (numeral, delta) = MarkdownMetricDelta.parse("### 4,210 {-8.5%}")
        assertEquals("### 4,210", numeral)
        assertNotNull(delta)
        assertEquals("-8.5%", delta!!.deltaText)
        assertEquals("↓", delta.arrow)
        assertEquals(MarkdownMetricDelta.Polarity.Negative, delta.polarity)
        assertEquals("Decreased by -8.5%", delta.accessibilityLabel)
    }

    @Test
    fun testInvertedPolarityGoodAndBadModifiers() {
        // Latency/churn reduction is good: {-0.4% good} -> downward arrow with Positive (green) sentiment
        val (_, goodDelta) = MarkdownMetricDelta.parse("### 1.18% {-0.4% good}")
        assertNotNull(goodDelta)
        assertEquals("-0.4%", goodDelta!!.deltaText)
        assertEquals("↓", goodDelta.arrow)
        assertEquals(MarkdownMetricDelta.Polarity.Positive, goodDelta.polarity)

        // Bounce rate increase is bad: {+12.0% bad} -> upward arrow with Negative (red) sentiment
        val (_, badDelta) = MarkdownMetricDelta.parse("### 34.5% {+12.0% bad}")
        assertNotNull(badDelta)
        assertEquals("+12.0%", badDelta!!.deltaText)
        assertEquals("↑", badDelta.arrow)
        assertEquals(MarkdownMetricDelta.Polarity.Negative, badDelta.polarity)
    }

    @Test
    fun testNeutralDeltaAndPeriodModifier() {
        val (_, neutralDelta) = MarkdownMetricDelta.parse("### 100 {0.0% period=\"vs last month\"}")
        assertNotNull(neutralDelta)
        assertEquals("0.0%", neutralDelta!!.deltaText)
        assertEquals("→", neutralDelta.arrow)
        assertEquals(MarkdownMetricDelta.Polarity.Neutral, neutralDelta.polarity)
        assertEquals("vs last month", neutralDelta.period)
        assertEquals("Unchanged at 0.0%, vs last month", neutralDelta.accessibilityLabel)
    }

    @Test
    fun testHeaderWithoutDeltaReturnsNull() {
        val (numeral, delta) = MarkdownMetricDelta.parse("### Simple Header Without Delta")
        assertEquals("### Simple Header Without Delta", numeral)
        assertNull(delta)
    }

    // MARK: - Group Layouts and Styles

    @Test
    fun testGroupLayoutFromString() {
        assertEquals(MarkdownGroup.Layout.Column, MarkdownGroup.Layout.fromString("column"))
        assertEquals(MarkdownGroup.Layout.Row, MarkdownGroup.Layout.fromString("row"))
        assertEquals(MarkdownGroup.Layout.Grid, MarkdownGroup.Layout.fromString("grid"))
        assertEquals(MarkdownGroup.Layout.Flow, MarkdownGroup.Layout.fromString("flow"))
        assertEquals(MarkdownGroup.Layout.Carousel, MarkdownGroup.Layout.fromString("carousel"))
        assertEquals(MarkdownGroup.Layout.Auto, MarkdownGroup.Layout.fromString("auto"))
        assertNull(MarkdownGroup.Layout.fromString("unknown_layout"))
    }

    @Test
    fun testGroupStyleFromStringAndChartTypes() {
        assertEquals(MarkdownGroup.Style.Card, MarkdownGroup.Style.fromString("card"))
        assertEquals(MarkdownGroup.Style.PositiveCard, MarkdownGroup.Style.fromString("positivecard"))
        assertEquals(MarkdownGroup.Style.NegativeCard, MarkdownGroup.Style.fromString("negativecard"))
        assertEquals(MarkdownGroup.Style.NeutralCard, MarkdownGroup.Style.fromString("neutralcard"))
        assertEquals(MarkdownGroup.Style.Hero, MarkdownGroup.Style.fromString("hero"))
        assertEquals(MarkdownGroup.Style.Skeleton, MarkdownGroup.Style.fromString("skeleton"))

        val spacer = MarkdownGroup.Style.fromString("spacer", mapOf("size" to "32"))
        assertTrue(spacer is MarkdownGroup.Style.Spacer)
        assertEquals(32, (spacer as MarkdownGroup.Style.Spacer).sizeDp)

        // Charts
        val bar = MarkdownGroup.Style.fromString("barchart")
        assertTrue(bar.isChart)
        assertEquals(MarkdownChartType.Bar, bar.chartType)

        val hBar = MarkdownGroup.Style.fromString("horizontalbarchart")
        assertTrue(hBar.isChart)
        assertEquals(MarkdownChartType.HorizontalBar, hBar.chartType)

        val line = MarkdownGroup.Style.fromString("linechart")
        assertTrue(line.isChart)
        assertEquals(MarkdownChartType.Line, line.chartType)

        val area = MarkdownGroup.Style.fromString("areachart")
        assertTrue(area.isChart)
        assertEquals(MarkdownChartType.Area, area.chartType)

        val pie = MarkdownGroup.Style.fromString("piechart")
        assertTrue(pie.isChart)
        assertEquals(MarkdownChartType.Pie, pie.chartType)
    }

    // MARK: - MarkdownTheme Defaults

    @Test
    fun testMarkdownThemeDefaults() {
        val theme = MarkdownTheme()
        assertNotNull(theme.colors)
        assertNotNull(theme.dimensions)
        assertEquals(16, theme.dimensions.contentSpacing.value.toInt())
        assertEquals(12, theme.dimensions.cardCornerRadius.value.toInt())
        assertEquals(140, theme.dimensions.gridMinCellWidth.value.toInt())
    }
}

