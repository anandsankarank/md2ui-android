package com.amdui.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import coil.compose.AsyncImage
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.adaptive.AdaptiveFlexLayout
import com.amdui.adaptive.AdaptiveVerticalLayout
import com.amdui.adaptive.MarkdownFlowLayout
import com.amdui.adaptive.MarkdownGridLayout
import com.amdui.adaptive.markdownBleedLayout
import androidx.compose.ui.graphics.luminance
import com.amdui.adaptive.markdownIgnoreInContainerSizing
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownRuleExprParser
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownTheme

val LocalIsInsideTableView = compositionLocalOf { false }

/**
 * Dispatcher composable rendering any [MarkdownBlockType] intermediate node.
 */
@Composable
fun MarkdownBlockView(
    block: MarkdownBlockType,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val customStyles = com.amdui.style.LocalMarkdownBlockStyles.current

    val blockKindKey = when (block) {
        is MarkdownBlockType.Header -> "header"
        is MarkdownBlockType.Paragraph -> "paragraph"
        is MarkdownBlockType.GroupBlock -> if (block.style.isChart) "chart" else "group"
        is MarkdownBlockType.ActionBlock -> "action"
        is MarkdownBlockType.InputBlock -> "input"
        is MarkdownBlockType.TableBlock -> "table"
        is MarkdownBlockType.AccordionBlock -> "accordion"
        is MarkdownBlockType.DividerBlock -> "divider"
        is MarkdownBlockType.BlockquoteBlock -> "blockquote"
        is MarkdownBlockType.CodeBlock -> "codeblock"
        is MarkdownBlockType.ImageBlock -> "image"
        is MarkdownBlockType.MediaBlock -> "media"
        is MarkdownBlockType.ListBlock -> "list"
        is MarkdownBlockType.ListItemBlock -> "listitem"
        is MarkdownBlockType.LoopBlock -> "loop"
        is MarkdownBlockType.ConditionalBlock -> "conditional"
        is MarkdownBlockType.SwitchBlock -> "switch"
        else -> null
    }

    val customStyleName = when (block) {
        is MarkdownBlockType.GroupBlock -> {
            (block.style as? MarkdownGroup.Style.Custom)?.name ?: block.attributes["style"]
        }
        is MarkdownBlockType.ActionBlock -> {
            (block.action.style as? MarkdownAction.Style.Custom)?.name
        }
        is MarkdownBlockType.InputBlock -> {
            block.input.style ?: block.input.attributes["style"]
        }
        else -> null
    }?.lowercase()

    val matchedKey = customStyleName?.takeIf { customStyles.containsKey(it) }
        ?: blockKindKey?.takeIf { customStyles.containsKey(it) }

    if (matchedKey != null) {
        val override = customStyles[matchedKey]
        if (override != null) {
            override(com.amdui.style.MarkdownBlockConfiguration(block) {
                DefaultMarkdownBlockView(block, modifier, state, onAction)
            })
            return
        }
    }

    DefaultMarkdownBlockView(block, modifier, state, onAction)
}

@Composable
fun DefaultMarkdownBlockView(
    block: MarkdownBlockType,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val theme = LocalMarkdownTheme.current
    val variables = state?.value ?: emptyMap()

    when (block) {
        is MarkdownBlockType.Header -> {
            val (fontSize, fontWeight, textStyle) = when (block.level) {
                1 -> Triple(28.sp, FontWeight.Bold, MaterialTheme.typography.headlineLarge)
                2 -> Triple(22.sp, FontWeight.Bold, MaterialTheme.typography.headlineSmall)
                3 -> Triple(18.sp, FontWeight.SemiBold, MaterialTheme.typography.titleLarge)
                4 -> Triple(16.sp, FontWeight.SemiBold, MaterialTheme.typography.titleMedium)
                5 -> Triple(14.sp, FontWeight.Medium, MaterialTheme.typography.titleSmall)
                else -> Triple(13.sp, FontWeight.Medium, MaterialTheme.typography.labelLarge)
            }

            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                MarkdownTextView(
                    text = block.text,
                    variables = variables,
                    fontSize = fontSize,
                    fontWeight = fontWeight,
                    style = textStyle,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )

                if (block.metric != null) {
                    MarkdownMetricView(
                        delta = block.metric,
                        modifier = Modifier.align(Alignment.CenterVertically)
                    )
                }
            }
        }

        is MarkdownBlockType.Paragraph -> {
            val inFlow = com.amdui.adaptive.LocalInFlowLayout.current
            MarkdownTextView(
                text = block.text,
                variables = variables,
                style = MaterialTheme.typography.bodyLarge,
                modifier = if (inFlow) modifier else modifier.fillMaxWidth()
            )
        }

        is MarkdownBlockType.SwitchBlock -> {
            RenderSwitchBlock(
                block = block,
                modifier = modifier,
                state = state,
                onAction = onAction
            )
        }

        is MarkdownBlockType.MediaBlock -> {
            MarkdownMediaView(
                media = block.media,
                modifier = modifier
            )
        }

        is MarkdownBlockType.GroupBlock -> {
            renderGroupBlock(block, modifier, state, onAction)
        }

        is MarkdownBlockType.ActionBlock -> {
            MarkdownActionView(
                action = block.action,
                modifier = modifier,
                state = state,
                onAction = onAction
            )
        }

        is MarkdownBlockType.InputBlock -> {
            MarkdownInputView(
                input = block.input,
                modifier = modifier,
                state = state
            )
        }

        is MarkdownBlockType.AccordionBlock -> {
            MarkdownAccordionView(
                accordion = block.accordion,
                modifier = modifier,
                state = state,
                onAction = onAction
            )
        }

        is MarkdownBlockType.ConditionalBlock -> {
            val isTrue = try {
                val expr = MarkdownRuleExprParser.parse(block.condition)
                expr.evaluate(variables)
            } catch (e: Exception) {
                false
            }

            val view = LocalView.current
            LaunchedEffect(isTrue) {
                if (isTrue && !block.announcement.isNullOrBlank()) {
                    val announcementText = resolveInterpolation(block.announcement, variables)
                    view.announceForAccessibility(announcementText)
                }
            }

            val activeChildren = if (isTrue) block.trueChildren else block.elseChildren
            val conditionalModifier = if (!block.announcement.isNullOrBlank()) {
                modifier.semantics {
                    liveRegion = LiveRegionMode.Polite
                }
            } else {
                modifier
            }

            if (activeChildren.size == 1) {
                MarkdownBlockView(activeChildren[0], modifier = conditionalModifier, state = state, onAction = onAction)
            } else if (activeChildren.isNotEmpty()) {
                Column(modifier = conditionalModifier) {
                    activeChildren.forEachIndexed { idx, child ->
                        MarkdownBlockView(child, state = state, onAction = onAction)
                        if (idx < activeChildren.size - 1) {
                            Spacer(modifier = Modifier.height(theme.dimensions.contentSpacing))
                        }
                    }
                }
            }
        }

        is MarkdownBlockType.CodeBlock -> {
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(theme.colors.codeBackground)
                    .border(1.dp, theme.colors.border, RoundedCornerShape(8.dp))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    Text(
                        text = block.code,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = theme.colors.codeText
                    )
                }
                if (!block.language.isNullOrBlank()) {
                    Text(
                        text = block.language.uppercase(),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = theme.colors.onSurfaceSecondary.copy(alpha = 0.7f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 6.dp, end = 8.dp)
                    )
                }
            }
        }

        is MarkdownBlockType.BlockquoteBlock -> {
            Row(modifier = modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .background(theme.colors.primary.copy(alpha = 0.5f), RoundedCornerShape(2.dp))
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    for (child in block.children) {
                        MarkdownBlockView(child, state = state, onAction = onAction)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }

        is MarkdownBlockType.ListBlock -> {
            Column(modifier = modifier.fillMaxWidth()) {
                block.items.forEachIndexed { index, item ->
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        val marker = if (block.isOrdered) "${(item.number ?: (index + 1))}." else "•"
                        Text(
                            text = marker,
                            fontWeight = FontWeight.Bold,
                            color = theme.colors.onSurfaceSecondary,
                            modifier = Modifier.width(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            for (child in item.content) {
                                MarkdownBlockView(child, state = state, onAction = onAction)
                            }
                        }
                    }
                }
            }
        }

        is MarkdownBlockType.TableBlock -> {
            MarkdownTableView(
                headers = block.headers,
                alignments = block.alignments,
                rows = block.rows,
                modifier = modifier.markdownIgnoreInContainerSizing()
            )
        }

        is MarkdownBlockType.DividerBlock -> {
            val isInsideTable = LocalIsInsideTableView.current
            val dividerModifier = if (isInsideTable) {
                modifier.fillMaxWidth().padding(start = 52.dp)
            } else if (block.isFullBleed) {
                modifier.fillMaxWidth().markdownBleedLayout()
            } else {
                modifier.fillMaxWidth().markdownIgnoreInContainerSizing()
            }
            HorizontalDivider(
                modifier = dividerModifier,
                color = theme.colors.divider,
                thickness = if (block.isFullBleed) 2.dp else 1.dp
            )
        }

        is MarkdownBlockType.LoopBlock -> {
            val listVar = variables[block.dataset]
            val items = (listVar as? MarkdownVariable.ArrayVal)?.items ?: emptyList()

            Column(modifier = modifier) {
                for ((idx, item) in items.withIndex()) {
                    val count = items.size
                    val loopVariables = variables.toMutableMap()
                    loopVariables[block.alias] = item
                    val flattened = item.flatten(block.alias)
                    loopVariables.putAll(flattened)
                    loopVariables["${block.alias}_index"] = MarkdownVariable.NumberVal(idx.toDouble())
                    loopVariables["\$index"] = MarkdownVariable.NumberVal(idx.toDouble())
                    loopVariables["\$count"] = MarkdownVariable.NumberVal(count.toDouble())
                    loopVariables["\$loop.index"] = MarkdownVariable.NumberVal(idx.toDouble())
                    loopVariables["\$loop.index1"] = MarkdownVariable.NumberVal((idx + 1).toDouble())
                    loopVariables["\$loop.count"] = MarkdownVariable.NumberVal(count.toDouble())
                    loopVariables["\$loop.isFirst"] = MarkdownVariable.BoolVal(idx == 0)
                    loopVariables["\$loop.isLast"] = MarkdownVariable.BoolVal(idx == count - 1)
                    loopVariables["\$loop.isEven"] = MarkdownVariable.BoolVal(idx % 2 == 0)
                    loopVariables["\$loop.isOdd"] = MarkdownVariable.BoolVal(idx % 2 != 0)

                    // Scoped state copy for iteration
                    val scopedState = androidx.compose.runtime.remember(item, idx, count, variables) {
                        androidx.compose.runtime.mutableStateOf(loopVariables.toMap())
                    }
                    scopedState.value = loopVariables.toMap()

                    for (child in block.templateChildren) {
                        MarkdownBlockView(child, state = scopedState, onAction = onAction)
                        Spacer(modifier = Modifier.height(theme.dimensions.contentSpacing))
                    }
                }
            }
        }

        is MarkdownBlockType.ImageBlock -> {
            val imageShape = when (block.shape.lowercase()) {
                "circle" -> CircleShape
                "square", "original" -> RoundedCornerShape(0.dp)
                else -> RoundedCornerShape(8.dp)
            }
            var imgModifier: Modifier = modifier
            if (block.width != null && block.height != null) {
                imgModifier = imgModifier.size(block.width.dp, block.height.dp)
            } else if (block.width != null) {
                imgModifier = imgModifier.width(block.width.dp)
            } else if (block.height != null) {
                imgModifier = imgModifier.height(block.height.dp)
            }
            imgModifier = imgModifier.clip(imageShape)

            AsyncImage(
                model = block.url,
                contentDescription = block.alt.ifEmpty { null },
                contentScale = ContentScale.Crop,
                modifier = imgModifier
            )
        }

        is MarkdownBlockType.ListItemBlock -> {
            Column(modifier = modifier) {
                for (child in block.content) {
                    MarkdownBlockView(child, state = state, onAction = onAction)
                }
            }
        }
    }
}

@Composable
private fun renderGroupBlock(
    group: MarkdownBlockType.GroupBlock,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val variables = state?.value ?: emptyMap()

    // Evaluate group-level if condition
    val ifExpr = group.attributes["if"]
    if (ifExpr != null) {
        val isTrue = try {
            val expr = MarkdownRuleExprParser.parse(ifExpr)
            expr.evaluate(variables)
        } catch (_: Exception) {
            false
        }
        if (!isTrue) {
            if (group.attributes["skeleton"] == "true" || group.style is MarkdownGroup.Style.Skeleton) {
                MarkdownSkeletonView(group = group, modifier = modifier)
            }
            return
        }
    }

    // Evaluate group-level unless condition
    val unlessExpr = group.attributes["unless"]
    if (unlessExpr != null) {
        val isTrue = try {
            val expr = MarkdownRuleExprParser.parse(unlessExpr)
            expr.evaluate(variables)
        } catch (_: Exception) {
            false
        }
        if (isTrue) {
            if (group.attributes["skeleton"] == "true" || group.style is MarkdownGroup.Style.Skeleton) {
                MarkdownSkeletonView(group = group, modifier = modifier)
            }
            return
        }
    }

    // Intercept chart container groups
    if (group.style.isChart) {
        val colorAttr = (group.attributes["color"] ?: group.attributes["palette"] ?: "").lowercase()
        val colorMode = when (colorAttr) {
            "same", "same-color", "samecolor", "single" -> com.amdui.entity.MarkdownChartColorMode.SameColor
            "monochrome", "mono", "shades" -> com.amdui.entity.MarkdownChartColorMode.Monochrome
            else -> com.amdui.entity.MarkdownChartColorMode.Standard
        }

        val selectionVar = group.attributes["selection"] ?: group.attributes["bind"]
        val triggers = buildList {
            group.attributes["onSelect"]?.let { s ->
                addAll(s.split(';').map { it.trim() }.filter { it.isNotEmpty() })
            }
            group.attributes["trigger"]?.let { s ->
                addAll(s.split(';').map { it.trim() }.filter { it.isNotEmpty() })
            }
        }
        val isInteractive = group.attributes["interactive"]?.lowercase() == "true" ||
            selectionVar != null || triggers.isNotEmpty()

        val tableIndex = group.children.indexOfFirst { it is MarkdownBlockType.TableBlock }
        if (tableIndex != -1) {
            val table = group.children[tableIndex] as MarkdownBlockType.TableBlock
            val chartData = com.amdui.entity.MarkdownChartParser.buildChartData(
                type = group.style.chartType,
                colorMode = colorMode,
                headers = table.headers,
                rows = table.rows,
                alignments = table.alignments,
                selectionVariable = selectionVar,
                triggers = triggers,
                isInteractive = isInteractive
            )
            if (chartData != null) {
                val nonTableBlocks = group.children.filterIndexed { index, _ -> index != tableIndex }
                Column(
                    modifier = modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (nonTableBlocks.isNotEmpty()) {
                        for (child in nonTableBlocks) {
                            MarkdownBlockView(child, state = state, onAction = onAction)
                        }
                    }
                    MarkdownChartView(
                        data = chartData,
                        state = state,
                        onAction = onAction
                    )
                }
                return
            }
        }
    }

    if (group.style is MarkdownGroup.Style.Skeleton && ifExpr == null && unlessExpr == null) {
        MarkdownSkeletonView(group = group, modifier = modifier)
        return
    }

    val theme = LocalMarkdownTheme.current

    val rawBgImage = group.bgImage ?: group.attributes["bg-image"] ?: group.attributes["bgImage"] ?: group.attributes["bg_image"]
    val resolvedBgImage = rawBgImage?.let { resolveInterpolation(it, variables).trim().trim('"', '\'') }?.takeIf { it.isNotEmpty() }
    val hasBgImage = resolvedBgImage != null
    val isHero = group.style == MarkdownGroup.Style.Hero

    val isTableView = group.style is MarkdownGroup.Style.TableView ||
        (group.style is MarkdownGroup.Style.Card && (group.attributes.containsKey("tableview") || group.children.any { it is MarkdownBlockType.ActionBlock && (it.action.style is MarkdownAction.Style.Chevron || it.action.attributes.containsKey("chevron")) }))

    val cornerRadius = when {
        isHero -> 0.dp
        group.style is MarkdownGroup.Style.Card ||
        group.style is MarkdownGroup.Style.PositiveCard ||
        group.style is MarkdownGroup.Style.NegativeCard ||
        group.style is MarkdownGroup.Style.NeutralCard ||
        group.style is MarkdownGroup.Style.TableView ||
        isTableView -> theme.dimensions.cardCornerRadius
        hasBgImage -> theme.dimensions.cardCornerRadius
        else -> 0.dp
    }
    val shape = RoundedCornerShape(cornerRadius)
    val inFlow = com.amdui.adaptive.LocalInFlowLayout.current

    val (styleModifier, paddingHorizontal, paddingVertical) = when (group.style) {
        MarkdownGroup.Style.TableView -> Triple(
            Modifier
                .then(if (inFlow) Modifier else Modifier.fillMaxWidth())
                .clip(shape)
                .border(1.dp, if (hasBgImage) Color.White.copy(alpha = 0.25f) else theme.colors.border, shape)
                .background(theme.colors.surface),
            0.dp,
            0.dp
        )
        MarkdownGroup.Style.Card -> Triple(
            Modifier
                .then(if (inFlow) Modifier else Modifier.fillMaxWidth())
                .clip(shape)
                .border(1.dp, if (hasBgImage) Color.White.copy(alpha = 0.25f) else theme.colors.border, shape)
                .background(theme.colors.surface),
            if (isTableView) 0.dp else theme.dimensions.compactCardPaddingHorizontal,
            if (isTableView) 0.dp else theme.dimensions.compactCardPaddingVertical
        )
        MarkdownGroup.Style.PositiveCard -> Triple(
            Modifier
                .clip(shape)
                .border(1.dp, if (hasBgImage) Color.White.copy(alpha = 0.25f) else theme.colors.positiveBorder, shape)
                .background(theme.colors.positiveBackground),
            theme.dimensions.compactCardPaddingHorizontal,
            theme.dimensions.compactCardPaddingVertical
        )
        MarkdownGroup.Style.NegativeCard -> Triple(
            Modifier
                .clip(shape)
                .border(1.dp, if (hasBgImage) Color.White.copy(alpha = 0.25f) else theme.colors.negativeBorder, shape)
                .background(theme.colors.negativeBackground),
            theme.dimensions.compactCardPaddingHorizontal,
            theme.dimensions.compactCardPaddingVertical
        )
        MarkdownGroup.Style.NeutralCard -> Triple(
            Modifier
                .clip(shape)
                .border(1.dp, if (hasBgImage) Color.White.copy(alpha = 0.25f) else theme.colors.neutralBorder, shape)
                .background(theme.colors.neutralBackground),
            theme.dimensions.compactCardPaddingHorizontal,
            theme.dimensions.compactCardPaddingVertical
        )
        MarkdownGroup.Style.Hero -> Triple(
            Modifier
                .markdownBleedLayout()
                .fillMaxWidth()
                .clip(shape)
                .background(theme.colors.surfaceVariant),
            20.dp,
            24.dp
        )
        is MarkdownGroup.Style.Spacer -> {
            Spacer(modifier = Modifier.height(group.style.sizeDp.dp))
            return
        }
        else -> Triple(
            if (hasBgImage) Modifier.clip(shape).border(1.dp, Color.White.copy(alpha = 0.25f), shape).background(theme.colors.surface) else Modifier,
            if (hasBgImage) theme.dimensions.compactCardPaddingHorizontal else 0.dp,
            if (hasBgImage) theme.dimensions.compactCardPaddingVertical else 0.dp
        )
    }

    val minHeightModifier = if (hasBgImage) {
        Modifier.defaultMinSize(minHeight = if (isHero) 200.dp else 120.dp)
    } else Modifier

    val finalBoxModifier = modifier
        .then(styleModifier)
        .then(minHeightModifier)

    val parentIsDark = LocalIsDarkBackground.current
    val isLightOverlay = (group.attributes["overlay"] ?: group.attributes["scrim"]) == "light"
    val groupIsDark = when {
        hasBgImage -> !isLightOverlay
        group.style is MarkdownGroup.Style.Card || group.style is MarkdownGroup.Style.TableView -> theme.colors.surface.luminance() < 0.5f
        group.style is MarkdownGroup.Style.PositiveCard -> theme.colors.positiveBackground.luminance() < 0.5f
        group.style is MarkdownGroup.Style.NegativeCard -> theme.colors.negativeBackground.luminance() < 0.5f
        group.style is MarkdownGroup.Style.NeutralCard -> theme.colors.neutralBackground.luminance() < 0.5f
        group.style is MarkdownGroup.Style.Hero -> if (hasBgImage) !isLightOverlay else theme.colors.surfaceVariant.luminance() < 0.5f
        else -> parentIsDark
    }

    val effectiveTheme = if (groupIsDark) {
        theme.copy(
            colors = theme.colors.copy(
                onSurface = Color.White,
                onSurfaceSecondary = Color(0xFFE5E7EB),
                primary = Color(0xFF93C5FD),
                border = Color.White.copy(alpha = 0.25f),
                divider = Color.White.copy(alpha = 0.25f)
            )
        )
    } else if (parentIsDark && !groupIsDark) {
        MarkdownTheme().colors.let { defaultColors ->
            theme.copy(
                colors = theme.colors.copy(
                    onSurface = defaultColors.onSurface,
                    onSurfaceSecondary = defaultColors.onSurfaceSecondary,
                    primary = defaultColors.primary,
                    border = defaultColors.border,
                    divider = defaultColors.divider
                )
            )
        }
    } else theme

    Box(modifier = finalBoxModifier) {
        if (resolvedBgImage != null) {
            AsyncImage(
                model = resolvedBgImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            val scrimColor = if (isLightOverlay) Color.White.copy(alpha = 0.55f) else Color.Black.copy(alpha = 0.45f)
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(scrimColor)
            )
        }

        val innerBoxModifier = if (inFlow) {
            Modifier.padding(horizontal = paddingHorizontal, vertical = paddingVertical)
        } else {
            Modifier
                .fillMaxWidth()
                .padding(horizontal = paddingHorizontal, vertical = paddingVertical)
        }

        Box(
            modifier = innerBoxModifier
        ) {
            CompositionLocalProvider(
                LocalMarkdownTheme provides effectiveTheme,
                LocalContentColor provides (if (groupIsDark) Color.White else effectiveTheme.colors.onSurface),
                LocalIsDarkBackground provides groupIsDark,
                LocalIsInsideTableView provides isTableView
            ) {
                // Apply Layout container
                when (group.layout) {
                    MarkdownGroup.Layout.Column -> {
                        val shouldFill = isTableView || !inFlow ||
                            group.style is MarkdownGroup.Style.Card ||
                            group.style is MarkdownGroup.Style.TableView ||
                            group.style is MarkdownGroup.Style.PositiveCard ||
                            group.style is MarkdownGroup.Style.NegativeCard ||
                            group.style is MarkdownGroup.Style.NeutralCard ||
                            group.style is MarkdownGroup.Style.Hero

                        AdaptiveVerticalLayout(
                            modifier = if (shouldFill) Modifier.fillMaxWidth() else Modifier,
                            spacing = if (isTableView) 0.dp else theme.dimensions.contentSpacing,
                            isFullWidth = shouldFill
                        ) {
                            RenderGroupChildren(group.children, state = state, onAction = onAction)
                        }
                    }

                    MarkdownGroup.Layout.Grid -> {
                        val cols = group.attributes["columns"]?.toIntOrNull()
                        MarkdownGridLayout(
                            columns = cols,
                            spacing = theme.dimensions.contentSpacing,
                            minCellWidth = theme.dimensions.gridMinCellWidth
                        ) {
                            RenderGroupChildren(group.children, state = state, onAction = onAction)
                        }
                    }

                    MarkdownGroup.Layout.Auto -> {
                        AdaptiveFlexLayout(spacing = theme.dimensions.contentSpacing) {
                            RenderGroupChildren(group.children, state = state, onAction = onAction)
                        }
                    }

                    MarkdownGroup.Layout.Flow -> {
                        MarkdownFlowLayout(
                            horizontalSpacing = 8.dp,
                            verticalSpacing = 8.dp
                        ) {
                            RenderGroupChildren(group.children, state = state, onAction = onAction)
                        }
                    }

                    MarkdownGroup.Layout.Carousel -> {
                        MarkdownCarouselView(
                            items = group.children,
                            modifier = Modifier.fillMaxWidth(),
                            state = state,
                            onAction = onAction
                        )
                    }

                    MarkdownGroup.Layout.Row -> {
                        val hasInputsOrGroups = group.children.any {
                            it is MarkdownBlockType.InputBlock || (it is MarkdownBlockType.GroupBlock && it.style !is MarkdownGroup.Style.Spacer)
                        }
                        val rowAlignment = if (hasInputsOrGroups && group.children.isNotEmpty()) Alignment.Top else Alignment.CenterVertically
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = rowAlignment,
                            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(theme.dimensions.contentSpacing)
                        ) {
                            for (child in group.children) {
                                if (child is MarkdownBlockType.GroupBlock && child.style is MarkdownGroup.Style.Spacer) {
                                    Spacer(modifier = Modifier.weight(1f))
                                } else if (child is MarkdownBlockType.ActionBlock) {
                                    MarkdownBlockView(child, state = state, onAction = onAction)
                                } else if (child is MarkdownBlockType.ImageBlock) {
                                    val imgMod = if (child.width == null && child.height == null) Modifier.size(72.dp) else Modifier
                                    MarkdownBlockView(child, modifier = imgMod, state = state, onAction = onAction)
                                } else if (child is MarkdownBlockType.GroupBlock) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MarkdownBlockView(child, state = state, onAction = onAction)
                                    }
                                } else if (child is MarkdownBlockType.InputBlock) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        MarkdownBlockView(child, state = state, onAction = onAction)
                                    }
                                } else {
                                    MarkdownBlockView(child, state = state, onAction = onAction)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RenderGroupChildren(
    children: List<MarkdownBlockType>,
    state: MutableState<Map<String, MarkdownVariable>>?,
    onAction: ((MarkdownAction) -> Unit)?
) {
    val variables = state?.value ?: emptyMap()
    for (child in children) {
        if (child is MarkdownBlockType.LoopBlock) {
            val listVar = variables[child.dataset]
            val items = (listVar as? MarkdownVariable.ArrayVal)?.items ?: emptyList()
            val count = items.size
            for ((idx, item) in items.withIndex()) {
                val loopVariables = variables.toMutableMap()
                loopVariables[child.alias] = item
                val flattened = item.flatten(child.alias)
                loopVariables.putAll(flattened)
                loopVariables["${child.alias}_index"] = MarkdownVariable.NumberVal(idx.toDouble())
                loopVariables["\$index"] = MarkdownVariable.NumberVal(idx.toDouble())
                loopVariables["\$count"] = MarkdownVariable.NumberVal(count.toDouble())
                loopVariables["\$loop.index"] = MarkdownVariable.NumberVal(idx.toDouble())
                loopVariables["\$loop.index1"] = MarkdownVariable.NumberVal((idx + 1).toDouble())
                loopVariables["\$loop.count"] = MarkdownVariable.NumberVal(count.toDouble())
                loopVariables["\$loop.isFirst"] = MarkdownVariable.BoolVal(idx == 0)
                loopVariables["\$loop.isLast"] = MarkdownVariable.BoolVal(idx == count - 1)
                loopVariables["\$loop.isEven"] = MarkdownVariable.BoolVal(idx % 2 == 0)
                loopVariables["\$loop.isOdd"] = MarkdownVariable.BoolVal(idx % 2 != 0)

                val scopedState = androidx.compose.runtime.remember(item, idx, count, variables) {
                    androidx.compose.runtime.mutableStateOf(loopVariables.toMap())
                }
                scopedState.value = loopVariables.toMap()
                for (templateChild in child.templateChildren) {
                    MarkdownBlockView(templateChild, state = scopedState, onAction = onAction)
                }
            }
        } else {
            MarkdownBlockView(child, state = state, onAction = onAction)
        }
    }
}

@Composable
private fun RenderSwitchBlock(
    block: MarkdownBlockType.SwitchBlock,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val theme = LocalMarkdownTheme.current
    val variables = state?.value ?: emptyMap()
    val rawCurrent = variables[block.variable]
    val currentVal = rawCurrent?.asString()

    val activeBranch = if (currentVal != null) {
        block.branches.firstOrNull {
            it.caseValue.trim().equals(currentVal.trim(), ignoreCase = true)
        }
    } else {
        block.branches.firstOrNull()
    }

    val activeCaseIdentifier = activeBranch?.caseValue ?: (currentVal ?: "default")
    val activeChildren = activeBranch?.children ?: block.defaultChildren

    // Handle timed automated state transitions: `after: <delay>s -> <target>`
    val delaySec = activeBranch?.transitionDelay
    val targetVal = activeBranch?.transitionTarget
    if (delaySec != null && targetVal != null) {
        LaunchedEffect(activeCaseIdentifier, delaySec, targetVal) {
            val delayMs = (delaySec * 1000).toLong()
            kotlinx.coroutines.delay(delayMs)
            state?.let { s ->
                val updated = s.value.toMutableMap()
                updated[block.variable] = MarkdownVariable.StringVal(targetVal)
                s.value = updated
            }
        }
    }

    val view = LocalView.current
    val announcement = activeBranch?.announcement
    if (!announcement.isNullOrBlank()) {
        LaunchedEffect(activeCaseIdentifier, announcement) {
            val announcementText = resolveInterpolation(announcement, variables)
            view.announceForAccessibility(announcementText)
        }
    }

    val switchModifier = if (!announcement.isNullOrBlank()) {
        modifier.semantics {
            liveRegion = LiveRegionMode.Polite
        }
    } else {
        modifier
    }

    if (activeChildren.size == 1) {
        MarkdownBlockView(activeChildren[0], modifier = switchModifier, state = state, onAction = onAction)
    } else if (activeChildren.isNotEmpty()) {
        Column(modifier = switchModifier) {
            activeChildren.forEachIndexed { idx, child ->
                MarkdownBlockView(child, state = state, onAction = onAction)
                if (idx < activeChildren.size - 1) {
                    Spacer(modifier = Modifier.height(theme.dimensions.contentSpacing))
                }
            }
        }
    }
}
