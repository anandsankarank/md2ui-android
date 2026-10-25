package com.amdui.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownChartColorMode
import com.amdui.entity.MarkdownChartData
import com.amdui.entity.MarkdownChartPoint
import com.amdui.entity.MarkdownChartSeries
import com.amdui.entity.MarkdownChartType
import com.amdui.entity.MarkdownVariable
import com.amdui.style.LocalMarkdownTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Native Jetpack Compose chart component rendering [MarkdownChartData] with Material Design 3 aesthetics.
 * Supports bar, horizontal bar, line, area, point, pie/donut, and progress charts with two-way state
 * binding, selection highlights, tooltips, and action triggers.
 */
@Composable
fun MarkdownChartView(
    data: MarkdownChartData,
    modifier: Modifier = Modifier,
    height: Dp = 240.dp,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val theme = LocalMarkdownTheme.current
    var localSelectedX by remember { mutableStateOf<String?>(null) }

    val boundVarName = data.selectionVariable?.trim('@')
    val activeSelectedX = if (boundVarName != null && state != null) {
        val v = state.value[boundVarName]
        val str = when (v) {
            is MarkdownVariable.StringVal -> v.value
            is MarkdownVariable.NumberVal -> if (v.value % 1.0 == 0.0) v.value.toInt().toString() else v.value.toString()
            else -> null
        }
        if (str.isNullOrEmpty()) null else str
    } else {
        localSelectedX
    }

    val handlePointSelection: (MarkdownChartPoint) -> Unit = { point ->
        if (!data.isInteractive) {
            // Non-interactive charts ignore clicks
        } else if (activeSelectedX == point.x) {
            // Deselect
            localSelectedX = null
            if (state != null) {
                val current = state.value.toMutableMap()
                if (boundVarName != null && boundVarName.isNotEmpty()) {
                    current.remove(boundVarName)
                }
                current.remove("selectedKey")
                current.remove("selectedItem")
                current.remove("selectedValue")
                current.remove("selectedTotal")
                current.remove("selectedFraction")
                current.remove("selectedPercent")
                state.value = current
            }
        } else {
            // Select
            localSelectedX = point.x
            if (state != null) {
                val current = state.value.toMutableMap()
                if (boundVarName != null && boundVarName.isNotEmpty()) {
                    current[boundVarName] = MarkdownVariable.StringVal(point.x)
                }
                current["selectedKey"] = MarkdownVariable.StringVal(point.x)
                current["selectedItem"] = MarkdownVariable.StringVal(point.x)
                current["selectedValue"] = MarkdownVariable.NumberVal(point.y)
                current["selectedTotal"] = MarkdownVariable.NumberVal(point.total)
                val fraction = if (point.total > 0) (point.y / point.total).coerceIn(0.0, 1.0) else 0.0
                current["selectedFraction"] = MarkdownVariable.NumberVal(fraction)
                current["selectedPercent"] = MarkdownVariable.NumberVal(round(fraction * 100))
                state.value = current
            }

            // Dispatch triggers
            if (data.triggers.isNotEmpty()) {
                for (triggerStr in data.triggers) {
                    val trigger = MarkdownAction.Trigger.parse(triggerStr)
                    if (trigger != null) {
                        onAction?.invoke(
                            MarkdownAction(
                                id = "chartSelection",
                                label = point.x,
                                trigger = trigger
                            )
                        )
                    }
                }
            }
        }
    }

    val palette = resolveColors(data, theme.colors.primary)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize()
    ) {
        when (data.type) {
            MarkdownChartType.Bar -> {
                BarChartView(
                    data = data,
                    height = height,
                    colors = palette,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.HorizontalBar -> {
                HorizontalBarChartView(
                    data = data,
                    colors = palette,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.Line -> {
                LineAreaChartView(
                    data = data,
                    height = height,
                    colors = palette,
                    isArea = false,
                    isPointOnly = false,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.Area -> {
                LineAreaChartView(
                    data = data,
                    height = height,
                    colors = palette,
                    isArea = true,
                    isPointOnly = false,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.Point -> {
                LineAreaChartView(
                    data = data,
                    height = height,
                    colors = palette,
                    isArea = false,
                    isPointOnly = true,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.Pie -> {
                PieDonutChartView(
                    data = data,
                    height = height,
                    colors = palette,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
            MarkdownChartType.Progress -> {
                ProgressChartView(
                    data = data,
                    colors = palette,
                    activeSelectedX = activeSelectedX,
                    onSelect = handlePointSelection
                )
            }
        }
    }
}

// MARK: - Color Palette Generator

private fun resolveColors(data: MarkdownChartData, accent: Color): List<Color> {
    val fallback = listOf(
        accent,
        Color(0xFF8B5CF6), // Purple
        Color(0xFF14B8A6), // Teal
        Color(0xFFF97316), // Orange
        Color(0xFF10B981), // Emerald
        Color(0xFFEC4899), // Pink
        Color(0xFF6366F1), // Indigo
        Color(0xFF06B6D4)  // Cyan
    )

    val count = max(1, if (data.type == MarkdownChartType.Pie || (data.series.size == 1 && data.type != MarkdownChartType.Progress)) {
        data.series.firstOrNull()?.points?.size ?: 1
    } else {
        data.series.size
    })

    return when (data.colorMode) {
        MarkdownChartColorMode.SameColor -> {
            List(count) { accent }
        }
        MarkdownChartColorMode.Monochrome -> {
            if (count == 1) listOf(accent)
            else {
                val minOpacity = 0.35f
                val step = (1.0f - minOpacity) / max(1, count - 1)
                List(count) { idx -> accent.copy(alpha = minOpacity + idx * step) }
            }
        }
        MarkdownChartColorMode.Standard -> {
            List(count) { idx -> fallback[idx % fallback.size] }
        }
    }
}

// MARK: - Tooltip View

@Composable
private fun MarkdownChartTooltipView(
    title: String,
    entries: List<Pair<String, Pair<String, Color?>>>,
    detail: String? = null,
    modifier: Modifier = Modifier
) {
    val theme = LocalMarkdownTheme.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = theme.colors.surface,
        shadowElevation = 3.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, theme.colors.border),
        modifier = modifier.padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = theme.colors.onSurface
            )
            detail?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = theme.colors.onSurfaceSecondary
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            for ((seriesName, valColor) in entries) {
                val (valueStr, color) = valColor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (color != null) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(color)
                        )
                    }
                    if (seriesName.isNotEmpty()) {
                        Text(
                            text = "$seriesName:",
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.colors.onSurfaceSecondary
                        )
                    }
                    Text(
                        text = valueStr,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = theme.colors.onSurface
                    )
                }
            }
        }
    }
}

// MARK: - Bar Chart

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BarChartView(
    data: MarkdownChartData,
    height: Dp,
    colors: List<Color>,
    activeSelectedX: String?,
    onSelect: (MarkdownChartPoint) -> Unit
) {
    val theme = LocalMarkdownTheme.current
    val categories = data.series.firstOrNull()?.points?.map { it.x } ?: emptyList()
    val allValues = data.series.flatMap { it.points.map { p -> p.y } }
    val maxVal = max(1.0, allValues.maxOrNull() ?: 1.0)

    val singleSeries = data.series.size == 1
    val colorPerCategory = singleSeries && data.colorMode == MarkdownChartColorMode.Standard

    // Tooltip data
    val selectedEntries = remember(activeSelectedX, data) {
        if (activeSelectedX == null) emptyList()
        else {
            data.series.mapIndexedNotNull { sIdx, series ->
                series.points.firstOrNull { it.x == activeSelectedX }?.let { pt ->
                    val color = if (colorPerCategory) {
                        val catIdx = categories.indexOf(pt.x)
                        if (catIdx >= 0) colors[catIdx % colors.size] else colors.first()
                    } else colors[sIdx % colors.size]
                    val formatted = formatNumber(pt.y)
                    series.name to (formatted to (if (!singleSeries) color else null))
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Multi-series Legend
        if (!singleSeries) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                data.series.forEachIndexed { idx, s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(colors[idx % colors.size])
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = s.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.colors.onSurfaceSecondary
                        )
                    }
                }
            }
        }

        // Active Tooltip
        AnimatedVisibility(
            visible = activeSelectedX != null && selectedEntries.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            MarkdownChartTooltipView(
                title = activeSelectedX ?: "",
                entries = selectedEntries,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Main Bar Plot Area
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val plotHeight = maxHeight - 32.dp

            // Background Grid Lines
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(plotHeight),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                for (step in 3 downTo 0) {
                    val tickVal = (maxVal * step / 3.0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = formatNumber(tickVal),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = theme.colors.onSurfaceSecondary.copy(alpha = 0.6f),
                            modifier = Modifier.width(36.dp),
                            textAlign = TextAlign.End
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(1.dp)
                                .background(theme.colors.divider.copy(alpha = 0.6f))
                        )
                    }
                }
            }

            // Columns Container
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 42.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                categories.forEachIndexed { catIdx, cat ->
                    val isSelected = activeSelectedX == cat
                    val isDimmed = activeSelectedX != null && !isSelected
                    val colAlpha by animateFloatAsState(
                        targetValue = if (isDimmed) 0.35f else 1.0f,
                        animationSpec = tween(250)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = {
                                    val pt = data.series.firstOrNull()?.points?.firstOrNull { it.x == cat }
                                    if (pt != null) onSelect(pt)
                                }
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom
                    ) {
                        // Bars Container
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(plotHeight)
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            data.series.forEachIndexed { sIdx, series ->
                                val pt = series.points.firstOrNull { it.x == cat }
                                val valNum = pt?.y ?: 0.0
                                val targetFraction = (valNum / maxVal).coerceIn(0.0, 1.0).toFloat()
                                val animatedFraction by animateFloatAsState(
                                    targetValue = targetFraction,
                                    animationSpec = tween(400, easing = FastOutSlowInEasing)
                                )

                                val barColor = if (colorPerCategory) {
                                    colors[catIdx % colors.size]
                                } else {
                                    colors[sIdx % colors.size]
                                }

                                val barModifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(fraction = animatedFraction.coerceAtLeast(0.015f))
                                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                    .background(barColor.copy(alpha = colAlpha))
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(
                                                2.dp,
                                                theme.colors.onSurface.copy(alpha = 0.8f),
                                                RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
                                            )
                                        } else Modifier
                                    )

                                Box(modifier = barModifier)
                                if (sIdx < data.series.size - 1) {
                                    Spacer(modifier = Modifier.width(2.dp))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Category Label
                        Text(
                            text = cat,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = if (isSelected) theme.colors.primary else theme.colors.onSurfaceSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.height(26.dp)
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Horizontal Bar Chart

@Composable
private fun HorizontalBarChartView(
    data: MarkdownChartData,
    colors: List<Color>,
    activeSelectedX: String?,
    onSelect: (MarkdownChartPoint) -> Unit
) {
    val theme = LocalMarkdownTheme.current
    val points = data.series.firstOrNull()?.points ?: emptyList()
    val maxVal = max(1.0, points.maxOfOrNull { it.y } ?: 1.0)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        points.forEachIndexed { idx, point ->
            val isSelected = activeSelectedX == point.x
            val isDimmed = activeSelectedX != null && !isSelected
            val alpha by animateFloatAsState(targetValue = if (isDimmed) 0.35f else 1.0f)
            val fraction = (point.y / maxVal).coerceIn(0.0, 1.0).toFloat()
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = tween(400, easing = FastOutSlowInEasing)
            )

            val barColor = colors[idx % colors.size]

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) theme.colors.surfaceVariant.copy(alpha = 0.7f) else Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(point) }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = point.x,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) theme.colors.primary else theme.colors.onSurface
                        )
                        Text(
                            text = formatNumber(point.y),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = theme.colors.onSurfaceSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(theme.colors.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = animatedFraction.coerceAtLeast(0.02f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(barColor.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Line & Area Chart

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineAreaChartView(
    data: MarkdownChartData,
    height: Dp,
    colors: List<Color>,
    isArea: Boolean,
    isPointOnly: Boolean,
    activeSelectedX: String?,
    onSelect: (MarkdownChartPoint) -> Unit
) {
    val theme = LocalMarkdownTheme.current
    val categories = data.series.firstOrNull()?.points?.map { it.x } ?: emptyList()
    val allValues = data.series.flatMap { it.points.map { p -> p.y } }
    val maxVal = max(1.0, allValues.maxOrNull() ?: 1.0)
    val minVal = min(0.0, allValues.minOrNull() ?: 0.0)
    val valRange = max(1.0, maxVal - minVal)

    val selectedEntries = remember(activeSelectedX, data) {
        if (activeSelectedX == null) emptyList()
        else {
            data.series.mapIndexedNotNull { sIdx, series ->
                series.points.firstOrNull { it.x == activeSelectedX }?.let { pt ->
                    series.name to (formatNumber(pt.y) to colors[sIdx % colors.size])
                }
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Legend
        if (data.series.size > 1) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                data.series.forEachIndexed { idx, s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(colors[idx % colors.size])
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = s.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = theme.colors.onSurfaceSecondary
                        )
                    }
                }
            }
        }

        // Active Tooltip
        AnimatedVisibility(
            visible = activeSelectedX != null && selectedEntries.isNotEmpty(),
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            MarkdownChartTooltipView(
                title = activeSelectedX ?: "",
                entries = selectedEntries,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }

        // Canvas Area
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            val dividerColor = theme.colors.divider
            val onSurfaceColor = theme.colors.onSurface
            val onSurfaceSecondaryColor = theme.colors.onSurfaceSecondary
            val primaryColor = theme.colors.primary

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(categories, data) {
                        detectTapGestures { offset ->
                            val leftPadding = 42.dp.toPx()
                            val plotWidth = size.width - leftPadding - 16.dp.toPx()
                            if (categories.size > 1 && offset.x >= leftPadding) {
                                val relX = offset.x - leftPadding
                                val colWidth = plotWidth / (categories.size - 1)
                                val tappedIdx = (relX / colWidth).roundToInt().coerceIn(0, categories.size - 1)
                                val cat = categories[tappedIdx]
                                val pt = data.series.firstOrNull()?.points?.firstOrNull { it.x == cat }
                                if (pt != null) onSelect(pt)
                            }
                        }
                    }
            ) {
                val leftPadding = 42.dp.toPx()
                val bottomPadding = 24.dp.toPx()
                val plotWidth = size.width - leftPadding - 16.dp.toPx()
                val plotHeight = size.height - bottomPadding

                // Horizontal gridlines
                for (step in 3 downTo 0) {
                    val y = (plotHeight * (3 - step) / 3.0).toFloat()
                    drawLine(
                        color = dividerColor.copy(alpha = 0.5f),
                        start = Offset(leftPadding, y),
                        end = Offset(size.width - 16.dp.toPx(), y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (categories.isEmpty()) return@Canvas

                val stepX = if (categories.size > 1) plotWidth / (categories.size - 1) else plotWidth / 2

                // Selected Category vertical dashed line
                val selectedIdx = categories.indexOf(activeSelectedX)
                if (selectedIdx >= 0) {
                    val selX = leftPadding + selectedIdx * stepX
                    drawLine(
                        color = primaryColor.copy(alpha = 0.6f),
                        start = Offset(selX, 0f),
                        end = Offset(selX, plotHeight),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    )
                }

                // Render each series
                data.series.forEachIndexed { sIdx, series ->
                    val seriesColor = colors[sIdx % colors.size]
                    val pointsList = mutableListOf<Offset>()

                    series.points.forEachIndexed { pIdx, pt ->
                        val x = leftPadding + pIdx * stepX
                        val normY = ((pt.y - minVal) / valRange).coerceIn(0.0, 1.0).toFloat()
                        val y = plotHeight - (normY * plotHeight)
                        pointsList.add(Offset(x, y))
                    }

                    if (pointsList.isEmpty()) return@forEachIndexed

                    if (!isPointOnly && pointsList.size > 1) {
                        // Smooth bezier path or polyline
                        val linePath = Path().apply {
                            moveTo(pointsList[0].x, pointsList[0].y)
                            for (i in 0 until pointsList.size - 1) {
                                val p0 = pointsList[i]
                                val p1 = pointsList[i + 1]
                                val controlX = (p0.x + p1.x) / 2f
                                cubicTo(controlX, p0.y, controlX, p1.y, p1.x, p1.y)
                            }
                        }

                        // Area gradient fill
                        if (isArea) {
                            val areaPath = Path().apply {
                                addPath(linePath)
                                lineTo(pointsList.last().x, plotHeight)
                                lineTo(pointsList.first().x, plotHeight)
                                close()
                            }
                            drawPath(
                                path = areaPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        seriesColor.copy(alpha = 0.35f),
                                        seriesColor.copy(alpha = 0.02f)
                                    ),
                                    startY = 0f,
                                    endY = plotHeight
                                )
                            )
                        }

                        // Line stroke
                        drawPath(
                            path = linePath,
                            color = seriesColor,
                            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Draw Point Marks
                    pointsList.forEachIndexed { pIdx, ptOffset ->
                        val cat = categories.getOrNull(pIdx)
                        val isSelected = activeSelectedX == cat
                        val radius = if (isSelected) 6.dp.toPx() else 4.dp.toPx()

                        // Outer ring
                        drawCircle(
                            color = if (isSelected) onSurfaceColor else seriesColor,
                            radius = radius + (if (isSelected) 2.dp.toPx() else 0f),
                            center = ptOffset,
                            style = Stroke(width = 2.dp.toPx())
                        )
                        // Inner circle
                        drawCircle(
                            color = if (isSelected) primaryColor else Color.White,
                            radius = radius,
                            center = ptOffset,
                            style = Fill
                        )
                    }
                }
            }

            // X-Axis Category Labels beneath plot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 42.dp, end = 16.dp)
                    .align(Alignment.BottomStart),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                categories.forEach { cat ->
                    val isSelected = activeSelectedX == cat
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isSelected) theme.colors.primary else theme.colors.onSurfaceSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

// MARK: - Pie / Donut Chart

@Composable
private fun PieDonutChartView(
    data: MarkdownChartData,
    height: Dp,
    colors: List<Color>,
    activeSelectedX: String?,
    onSelect: (MarkdownChartPoint) -> Unit
) {
    val theme = LocalMarkdownTheme.current
    val points = data.series.firstOrNull()?.points ?: emptyList()
    val totalVal = points.sumOf { max(0.0, it.y) }
    val safeTotal = if (totalVal > 0) totalVal else 1.0

    val selectedPoint = remember(activeSelectedX, points) {
        points.firstOrNull { it.x == activeSelectedX }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .padding(8.dp),
            contentAlignment = Alignment.Center
        ) {
            val chartSizePx = min(constraints.maxWidth, constraints.maxHeight).toFloat()
            val strokeWidthPx = chartSizePx * 0.22f

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(points, safeTotal) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            val dist = sqrt(dx * dx + dy * dy)
                            val outerRadius = chartSizePx / 2f
                            val innerRadius = outerRadius - strokeWidthPx

                            // Check if tap fell inside donut ring
                            if (dist in (innerRadius * 0.6f)..(outerRadius * 1.2f)) {
                                var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                                if (angle < 0) angle += 360f
                                // Align 0 with -90 (top)
                                val normalizedAngle = (angle + 90f) % 360f

                                var cumSweep = 0f
                                for (pt in points) {
                                    val sweep = ((max(0.0, pt.y) / safeTotal) * 360f).toFloat()
                                    if (normalizedAngle >= cumSweep && normalizedAngle < (cumSweep + sweep)) {
                                        onSelect(pt)
                                        break
                                    }
                                    cumSweep += sweep
                                }
                            }
                        }
                    }
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (chartSizePx - strokeWidthPx) / 2f

                var startAngle = -90f

                points.forEachIndexed { idx, pt ->
                    val isSelected = activeSelectedX == pt.x
                    val isDimmed = activeSelectedX != null && !isSelected
                    val sliceColor = colors[idx % colors.size]
                    val sweep = ((max(0.0, pt.y) / safeTotal) * 360f).toFloat()

                    val curStrokeWidth = if (isSelected) strokeWidthPx * 1.15f else strokeWidthPx
                    val curRadius = if (isSelected) baseRadius + 3.dp.toPx() else baseRadius
                    val curAlpha = if (isDimmed) 0.35f else 1.0f

                    // Draw arc slice
                    drawArc(
                        color = sliceColor.copy(alpha = curAlpha),
                        startAngle = startAngle + 1.2f, // Small gap between slices
                        sweepAngle = (sweep - 2.4f).coerceAtLeast(1.5f),
                        useCenter = false,
                        topLeft = Offset(center.x - curRadius, center.y - curRadius),
                        size = Size(curRadius * 2, curRadius * 2),
                        style = Stroke(width = curStrokeWidth, cap = StrokeCap.Round)
                    )

                    startAngle += sweep
                }
            }

            // Center Content (Donut hole)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(16.dp)
            ) {
                if (selectedPoint != null) {
                    val percent = ((selectedPoint.y / safeTotal) * 100).roundToInt()
                    Text(
                        text = selectedPoint.x,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.colors.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$percent%",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = theme.colors.primary
                    )
                    Text(
                        text = formatNumber(selectedPoint.y),
                        style = MaterialTheme.typography.labelSmall,
                        color = theme.colors.onSurfaceSecondary
                    )
                } else {
                    Text(
                        text = data.xLabel.ifEmpty { "Distribution" },
                        style = MaterialTheme.typography.labelMedium,
                        color = theme.colors.onSurfaceSecondary,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = formatNumber(totalVal),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = theme.colors.onSurface
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Donut Legend with chips
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            points.forEachIndexed { idx, pt ->
                val isSelected = activeSelectedX == pt.x
                val sliceColor = colors[idx % colors.size]
                val percent = ((max(0.0, pt.y) / safeTotal) * 100).roundToInt()

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) sliceColor.copy(alpha = 0.15f) else Color.Transparent,
                    border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, sliceColor) else null,
                    modifier = Modifier.clickable { onSelect(pt) }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(sliceColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${pt.x} ($percent%)",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            ),
                            color = theme.colors.onSurface
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Progress Chart

@Composable
private fun ProgressChartView(
    data: MarkdownChartData,
    colors: List<Color>,
    activeSelectedX: String?,
    onSelect: (MarkdownChartPoint) -> Unit
) {
    val theme = LocalMarkdownTheme.current
    val points = data.series.firstOrNull()?.points ?: emptyList()

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        points.forEachIndexed { idx, point ->
            val total = if (point.total > 0) point.total else 100.0
            val fraction = (point.y / total).coerceIn(0.0, 1.0).toFloat()
            val percentInt = (fraction * 100).roundToInt()
            val barColor = colors[idx % colors.size]

            val isSelected = activeSelectedX == point.x
            val isDimmed = activeSelectedX != null && !isSelected
            val alpha by animateFloatAsState(targetValue = if (isDimmed) 0.35f else 1.0f)
            val animatedFraction by animateFloatAsState(
                targetValue = fraction,
                animationSpec = tween(400, easing = FastOutSlowInEasing)
            )

            Card(
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) theme.colors.surfaceVariant.copy(alpha = 0.7f) else Color.Transparent
                ),
                border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, barColor.copy(alpha = 0.8f)) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelect(point) }
                    )
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = point.x,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = if (isSelected) barColor else theme.colors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = barColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = if (point.total != 100.0 && point.total > 0) {
                                    "${point.y.toInt()}/${point.total.toInt()} ($percentInt%)"
                                } else {
                                    "$percentInt%"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = barColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Progress Track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(theme.colors.surfaceVariant)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(fraction = animatedFraction.coerceAtLeast(0.01f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(4.dp))
                                .background(barColor.copy(alpha = alpha))
                        )
                    }
                }
            }
        }
    }
}

// MARK: - Format Utilities

private fun formatNumber(value: Double): String {
    return when {
        value >= 1_000_000 -> {
            val v = value / 1_000_000.0
            if (v % 1.0 == 0.0) "${v.toInt()}M" else String.format("%.1fM", v)
        }
        value >= 1_000 -> {
            val v = value / 1_000.0
            if (v % 1.0 == 0.0) "${v.toInt()}k" else String.format("%.1fk", v)
        }
        value % 1.0 == 0.0 -> value.toInt().toString()
        else -> String.format("%.1f", value)
    }
}
