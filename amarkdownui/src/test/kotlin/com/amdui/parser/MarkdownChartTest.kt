package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownChartColorMode
import com.amdui.entity.MarkdownChartParser
import com.amdui.entity.MarkdownChartType
import com.amdui.entity.MarkdownGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownChartTest {

    @Test
    fun testCleanNumber() {
        assertEquals(42500.0, MarkdownChartParser.cleanNumber("42500")!!, 0.001)
        assertEquals(42500.0, MarkdownChartParser.cleanNumber("42,500")!!, 0.001)
        assertEquals(42500.0, MarkdownChartParser.cleanNumber("$42,500")!!, 0.001)
        assertEquals(120.50, MarkdownChartParser.cleanNumber("€120.50")!!, 0.001)
        assertEquals(99.0, MarkdownChartParser.cleanNumber("£99")!!, 0.001)
        assertEquals(94.0, MarkdownChartParser.cleanNumber("94%")!!, 0.001)
        assertEquals(98000.0, MarkdownChartParser.cleanNumber("$98k")!!, 0.001)
        assertEquals(118000.0, MarkdownChartParser.cleanNumber("$118k")!!, 0.001)
        assertEquals(3500000.0, MarkdownChartParser.cleanNumber("3.5M")!!, 0.001)
        assertEquals(24.0, MarkdownChartParser.cleanNumber("24ms")!!, 0.001)
        assertEquals(-18.4, MarkdownChartParser.cleanNumber("-18.4")!!, 0.001)
        assertEquals(-50.0, MarkdownChartParser.cleanNumber("(50)")!!, 0.001)
    }

    @Test
    fun testBuildChartDataBar() {
        val headers = listOf("Channel", "Sessions")
        val rows = listOf(
            listOf("Organic Search", "42500"),
            listOf("Paid Social", "18200"),
            listOf("Direct", "26800")
        )

        val chartData = MarkdownChartParser.buildChartData(
            type = MarkdownChartType.Bar,
            colorMode = MarkdownChartColorMode.Standard,
            headers = headers,
            rows = rows,
            selectionVariable = "@selectedChannel",
            triggers = listOf("event:channelSelected")
        )

        assertNotNull(chartData)
        assertEquals(MarkdownChartType.Bar, chartData!!.type)
        assertEquals("Channel", chartData.xLabel)
        assertEquals(1, chartData.series.size)
        assertEquals("Sessions", chartData.series[0].name)
        assertEquals(3, chartData.series[0].points.size)
        assertEquals("Organic Search", chartData.series[0].points[0].x)
        assertEquals(42500.0, chartData.series[0].points[0].y, 0.001)
        assertEquals("@selectedChannel", chartData.selectionVariable)
        assertTrue(chartData.isInteractive)
        assertEquals(listOf("event:channelSelected"), chartData.triggers)
    }

    @Test
    fun testBuildChartDataMultiSeriesLine() {
        val headers = listOf("Month", "2025", "2026")
        val rows = listOf(
            listOf("Jan", "$98k", "$118k"),
            listOf("Feb", "$102k", "$124k"),
            listOf("Mar", "$110k", "$131k")
        )

        val chartData = MarkdownChartParser.buildChartData(
            type = MarkdownChartType.Line,
            colorMode = MarkdownChartColorMode.Standard,
            headers = headers,
            rows = rows,
            isInteractive = true
        )

        assertNotNull(chartData)
        assertEquals(MarkdownChartType.Line, chartData!!.type)
        assertEquals(2, chartData.series.size)
        assertEquals("2025", chartData.series[0].name)
        assertEquals("2026", chartData.series[1].name)
        assertEquals(98000.0, chartData.series[0].points[0].y, 0.001)
        assertEquals(118000.0, chartData.series[1].points[0].y, 0.001)
    }

    @Test
    fun testBuildChartDataProgress() {
        val headers = listOf("Objective", "Attainment")
        val rows = listOf(
            listOf("Reduce Churn Below 1%", "94%"),
            listOf("Ship Analytics v2", "68%"),
            listOf("Expand EU Region", "45%")
        )

        val chartData = MarkdownChartParser.buildChartData(
            type = MarkdownChartType.Progress,
            headers = headers,
            rows = rows,
            selectionVariable = "@selectedGoal"
        )

        assertNotNull(chartData)
        assertEquals(MarkdownChartType.Progress, chartData!!.type)
        assertEquals(1, chartData.series.size)
        assertEquals(3, chartData.series[0].points.size)
        assertEquals(94.0, chartData.series[0].points[0].y, 0.001)
        assertEquals(100.0, chartData.series[0].points[0].total, 0.001)
    }

    @Test
    fun testChartGroupParser() {
        val markdown = """
            ::: barChart selection: @selectedChannel trigger: event:channelSelected
            #### Sessions by Acquisition Channel
            Tap a channel to inspect session volume for the current month.

            | Channel | Sessions |
            | :--- | ---: |
            | Organic Search | 42500 |
            | Paid Social | 18200 |
            :::
        """.trimIndent()

        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        val blocks = accumulator.getResult()

        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.GroupBlock)
        val group = blocks[0] as MarkdownBlockType.GroupBlock
        assertTrue(group.style.isChart)
        assertEquals(MarkdownChartType.Bar, group.style.chartType)
        assertEquals("@selectedChannel", group.attributes["selection"])
        assertEquals("event:channelSelected", group.attributes["trigger"])

        val tableBlock = group.children.filterIsInstance<MarkdownBlockType.TableBlock>().firstOrNull()
        assertNotNull(tableBlock)
        assertEquals(listOf("Channel", "Sessions"), tableBlock!!.headers)
        assertEquals(2, tableBlock.rows.size)
    }

    @Test
    fun testChartsMduiBlocks() {
        val resource = requireNotNull(javaClass.classLoader?.getResource("mdui/Charts.mdui")) {
            "mdui/Charts.mdui resource not found"
        }
        val content = resource.readText()
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(content)
        val blocks = accumulator.getResult()

        println("=== ALL BLOCKS FROM Charts.mdui ===")
        blocks.forEachIndexed { i, b ->
            println("[$i] ${b.javaClass.simpleName}: $b")
            if (b is MarkdownBlockType.GroupBlock) {
                println("    layout=${b.layout}, style=${b.style}, childrenCount=${b.children.size}")
                b.children.forEachIndexed { ci, cb ->
                    println("      [$ci] ${cb.javaClass.simpleName}: $cb")
                }
            }
        }
    }
}
