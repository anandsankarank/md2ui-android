package com.amdui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import com.amdui.adaptive.AdaptiveVerticalLayout
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownTheme
import com.amdui.style.MarkdownThemeProvider
import com.amdui.ui.MarkdownBlockView

/**
 * Primary Composable entry point for AMarkdownUI on Android (ADR 007).
 *
 * Parses Markdown documents containing interactive layouts, forms, actions, and KPI metrics,
 * rendering them as high-performance Jetpack Compose views.
 *
 * Example:
 * ```kotlin
 * @Composable
 * fun ProductOverview() {
 *     val state = remember { mutableStateOf<Map<String, MarkdownVariable>>(emptyMap()) }
 *     MarkdownView(
 *         markdown = """
 *             # Summer Collection {+24.5%}
 *             ::: grid (columns: 2)
 *             ::: card
 *             ### Album One
 *             Price: $24.99
 *             :::
 *             ::: card
 *             ### Album Two
 *             Price: $19.99
 *             :::
 *             :::
 *         """.trimIndent(),
 *         state = state,
 *         onAction = { action -> /* handle action */ }
 *     )
 * }
 * ```
 */
@Composable
fun MarkdownView(
    markdown: String,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    theme: MarkdownTheme? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val internalState = remember { mutableStateOf<Map<String, MarkdownVariable>>(emptyMap()) }
    val effectiveState = state ?: internalState

    // Track array signature so loop blocks re-expand when array items are inserted, removed, or mutated
    val arraySignature = effectiveState.value.filter { it.value is MarkdownVariable.ArrayVal }

    // Parse AST and extract declared data variables
    val parsedData = remember(markdown, arraySignature) {
        val parser = MarkdownSAXParser()
        for ((k, v) in effectiveState.value) {
            parser.setVariable(k, v)
            if (v is MarkdownVariable.ArrayVal) {
                parser.parsedRecords[k] = v.asLoopRecords()
            }
        }
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)

        ParsedMarkdownResult(
            blocks = accumulator.getResult(),
            initialVariables = parser.variables
        )
    }

    // Merge declared document variables into state upon initialization
    LaunchedEffect(parsedData) {
        val merged = effectiveState.value.toMutableMap()
        val inputIds = mutableSetOf<String>()
        fun collectInputs(blocks: List<MarkdownBlockType>) {
            for (b in blocks) {
                when (b) {
                    is MarkdownBlockType.InputBlock -> inputIds.add(b.input.id)
                    is MarkdownBlockType.GroupBlock -> collectInputs(b.children)
                    is MarkdownBlockType.ConditionalBlock -> {
                        collectInputs(b.trueChildren)
                        collectInputs(b.elseChildren)
                    }
                    is MarkdownBlockType.AccordionBlock -> collectInputs(b.children)
                    is MarkdownBlockType.BlockquoteBlock -> collectInputs(b.children)
                    is MarkdownBlockType.ListBlock -> b.items.forEach { collectInputs(it.content) }
                    is MarkdownBlockType.LoopBlock -> collectInputs(b.templateChildren)
                    else -> {}
                }
            }
        }
        collectInputs(parsedData.blocks)

        for ((k, v) in parsedData.initialVariables) {
            if (!merged.containsKey(k) || !inputIds.contains(k)) {
                merged[k] = v
            }
        }
        effectiveState.value = merged
    }

    val content = @Composable {
        val activeTheme = LocalMarkdownTheme.current
        AdaptiveVerticalLayout(
            modifier = modifier.fillMaxWidth(),
            spacing = activeTheme.dimensions.contentSpacing,
            isFullWidth = true
        ) {
            for (block in parsedData.blocks) {
                MarkdownBlockView(
                    block = block,
                    state = effectiveState,
                    onAction = onAction
                )
            }
        }
    }

    val inputErrors = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val documentInputs = remember(parsedData.blocks) {
        com.amdui.parser.MarkdownFormValidator.collectInputs(parsedData.blocks)
    }

    val systemDark = isSystemInDarkTheme()
    val isDarkBackground = theme?.let { it.colors.onSurface.luminance() > 0.5f } ?: systemDark

    CompositionLocalProvider(
        LocalIsDarkBackground provides isDarkBackground,
        com.amdui.ui.LocalInputErrors provides inputErrors,
        com.amdui.ui.LocalDocumentInputs provides documentInputs
    ) {

        if (theme != null) {
            MarkdownThemeProvider(theme = theme, isDark = isDarkBackground) {
                content()
            }
        } else {
            content()
        }
    }
}

private data class ParsedMarkdownResult(
    val blocks: List<MarkdownBlockType>,
    val initialVariables: Map<String, MarkdownVariable>
)
