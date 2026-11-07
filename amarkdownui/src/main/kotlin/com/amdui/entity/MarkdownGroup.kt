package com.amdui.entity

/**
 * Semantic container layout archetypes and styles (ADR 002).
 * Strictly standardizes on the 10 canonical semantic styles.
 */
object MarkdownGroup {
    enum class Layout {
        Column,
        Row,
        Grid,
        Flow,
        Carousel,
        Auto;

        companion object {
            fun fromString(str: String): Layout? = when (str.trim().lowercase()) {
                "column" -> Column
                "row" -> Row
                "grid" -> Grid
                "flow" -> Flow
                "carousel" -> Carousel
                "auto" -> Auto
                else -> null
            }
        }
    }

    sealed class Style {
        object Plain : Style()
        object Card : Style()
        object PositiveCard : Style()
        object NegativeCard : Style()
        object NeutralCard : Style()
        object Hero : Style()
        object Skeleton : Style()
        data class Spacer(val sizeDp: Int = 16) : Style()
        object TableView : Style()
        object Chart : Style()
        object BarChart : Style()
        object HorizontalBarChart : Style()
        object LineChart : Style()
        object AreaChart : Style()
        object PointChart : Style()
        object PieChart : Style()
        object ProgressChart : Style()
        data class Custom(val name: String, val attributes: Map<String, String>) : Style()

        val isChart: Boolean
            get() = when (this) {
                is Chart, is BarChart, is HorizontalBarChart, is LineChart,
                is AreaChart, is PointChart, is PieChart, is ProgressChart -> true
                is Custom -> name.lowercase() in setOf(
                    "chart", "barchart", "horizontalbarchart", "linechart",
                    "areachart", "pointchart", "scatterchart", "piechart",
                    "donutchart", "progresschart", "progress"
                )
                else -> false
            }

        val chartType: MarkdownChartType
            get() = when (this) {
                is Chart, is BarChart -> MarkdownChartType.Bar
                is HorizontalBarChart -> MarkdownChartType.HorizontalBar
                is LineChart -> MarkdownChartType.Line
                is AreaChart -> MarkdownChartType.Area
                is PointChart -> MarkdownChartType.Point
                is PieChart -> MarkdownChartType.Pie
                is ProgressChart -> MarkdownChartType.Progress
                is Custom -> when (name.lowercase()) {
                    "horizontalbarchart" -> MarkdownChartType.HorizontalBar
                    "linechart" -> MarkdownChartType.Line
                    "areachart" -> MarkdownChartType.Area
                    "pointchart", "scatterchart" -> MarkdownChartType.Point
                    "piechart", "donutchart" -> MarkdownChartType.Pie
                    "progresschart", "progress" -> MarkdownChartType.Progress
                    else -> MarkdownChartType.Bar
                }
                else -> MarkdownChartType.Bar
            }

        companion object {
            fun fromString(str: String, attributes: Map<String, String> = emptyMap()): Style {
                val lower = str.trim().lowercase()
                return when {
                    lower == "plain" -> Plain
                    lower == "card" -> Card
                    lower == "positivecard" || lower == "card-positive" -> PositiveCard
                    lower == "negativecard" || lower == "card-negative" -> NegativeCard
                    lower == "neutralcard" || lower == "card-neutral" -> NeutralCard
                    lower == "hero" -> Hero
                    lower == "skeleton" || lower == "card+skeleton" || lower == "skeleton+card" -> Skeleton
                    lower == "spacer" -> {
                        val size = attributes["size"]?.toIntOrNull()
                            ?: attributes["height"]?.toIntOrNull()
                            ?: 16
                        Spacer(size)
                    }
                    lower == "tableview" || lower == "list" -> TableView
                    lower == "chart" -> Chart
                    lower == "barchart" -> BarChart
                    lower == "horizontalbarchart" -> HorizontalBarChart
                    lower == "linechart" -> LineChart
                    lower == "areachart" -> AreaChart
                    lower == "pointchart" || lower == "scatterchart" -> PointChart
                    lower == "piechart" || lower == "donutchart" -> PieChart
                    lower == "progresschart" || lower == "progress" -> ProgressChart
                    lower.contains(':') -> Custom(str.trim(), attributes)
                    else -> Custom(str.trim(), attributes)
                }
            }
        }
    }
}
