package com.amdui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.amdui.adaptive.AdaptiveVerticalLayout
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownBlockStyles
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownBlockContent
import com.amdui.style.MarkdownTheme
import com.amdui.style.MarkdownThemeProvider
import com.amdui.ui.MarkdownBlockView

val LocalMarkdownPanels = compositionLocalOf<Map<String, MarkdownSAXParser.PanelData>> { emptyMap() }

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
 *             ::: grid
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
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkdownView(
    markdown: String,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    theme: MarkdownTheme? = null,
    blockStyles: Map<String, MarkdownBlockContent> = emptyMap(),
    onAction: ((MarkdownAction) -> Unit)? = null,
    onSubmit: ((formId: String, values: Map<String, MarkdownVariable>) -> Unit)? = null,
    onTelemetry: ((component: String, event: String, id: String) -> Unit)? = null
) {
    val internalState = remember { mutableStateOf<Map<String, MarkdownVariable>>(emptyMap()) }
    val effectiveState = state ?: internalState

    // Track array signature so loop blocks re-expand when array items are inserted, removed, or mutated
    val arraySignature = effectiveState.value.filter { it.value is MarkdownVariable.ArrayVal }

    // Parse AST and extract declared data variables and panel definitions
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
            initialVariables = parser.variables,
            panelDefinitions = parser.panelDefinitions.toMap(),
            rules = parser.rules.toList(),
            footnoteDefinitions = parser.footnoteDefinitions.toMap()
        )
    }

    val parentPanels = LocalMarkdownPanels.current
    val allPanels = remember(parentPanels, parsedData.panelDefinitions) {
        parentPanels + parsedData.panelDefinitions
    }

    var activeSheetPanel by remember { mutableStateOf<MarkdownSAXParser.PanelData?>(null) }
    var activeAlertDialog by remember { mutableStateOf<MarkdownSAXParser.PanelData?>(null) }
    var activePagePanel by remember { mutableStateOf<MarkdownSAXParser.PanelData?>(null) }
    var activeActionSheetPanel by remember { mutableStateOf<MarkdownSAXParser.PanelData?>(null) }
    var activeFootnote by remember { mutableStateOf<Pair<String, String>?>(null) }

    val inputErrors = remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    val documentInputs = remember(parsedData.blocks) {
        com.amdui.parser.MarkdownFormValidator.collectInputs(parsedData.blocks)
    }

    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    val internalOnAction: (MarkdownAction) -> Unit = { action ->
        onTelemetry?.invoke("action", "tap", action.id)
        val current = effectiveState.value.toMutableMap()
        val shouldProceed = com.amdui.ui.executeActionTrigger(
            trigger = action.trigger,
            state = current,
            documentInputs = documentInputs,
            documentRules = parsedData.rules,
            inputErrors = inputErrors,
            blocks = parsedData.blocks
        )
        if (shouldProceed) {
            if (current != effectiveState.value) {
                effectiveState.value = current
            }
            val openPanels = MarkdownAction.Trigger.findAllOpenPanels(action.trigger)
            for (openPanel in openPanels) {
                val panel = allPanels[openPanel.panelId]
                if (panel != null) {
                    when (panel.displayMode.lowercase()) {
                        "alert" -> activeAlertDialog = panel
                        "page" -> activePagePanel = panel
                        "actionsheet", "action-sheet" -> activeActionSheetPanel = panel
                        else -> activeSheetPanel = panel
                    }
                    onTelemetry?.invoke("panel", "open", openPanel.panelId)
                }
            }
            for (openUrl in MarkdownAction.Trigger.findAllOpenUrls(action.trigger)) {
                try {
                    uriHandler.openUri(openUrl.url)
                } catch (_: Exception) {}
            }
            if (MarkdownAction.Trigger.isDismiss(action.trigger)) {
                activeSheetPanel = null
                activeAlertDialog = null
                activePagePanel = null
                activeActionSheetPanel = null
                activeFootnote = null
            }
            if (activeAlertDialog != null && openPanels.isEmpty()) {
                activeAlertDialog = null
            }
            val snapshot = current.toMap()
            val submits = MarkdownAction.Trigger.findAllSubmits(action.trigger)
            for (submit in submits) {
                onSubmit?.invoke(submit.formId, snapshot)
            }
            val primaryAction = if (submits.isNotEmpty()) {
                action.copy(submittedValues = snapshot)
            } else {
                action
            }
            onAction?.invoke(primaryAction)

            // If this is a Composite trigger containing chained Action payloads, dispatch each chained Action payload
            if (action.trigger is MarkdownAction.Trigger.Composite) {
                val subActions = MarkdownAction.Trigger.findAllActions(action.trigger)
                for (subAct in subActions) {
                    onAction?.invoke(
                        action.copy(
                            trigger = subAct,
                            submittedValues = if (submits.isNotEmpty()) snapshot else null
                        )
                    )
                }
            }
        }
    }

    // Merge declared document variables and input default values into state upon initialization
    LaunchedEffect(parsedData) {
        val merged = effectiveState.value.toMutableMap()
        seedDocumentVariablesAndInputDefaults(parsedData.blocks, parsedData.initialVariables, merged)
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
                    onAction = internalOnAction
                )
            }

            // Footnote definitions footer section
            if (parsedData.footnoteDefinitions.isNotEmpty()) {
                val isDark = LocalIsDarkBackground.current
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = activeTheme.dimensions.contentSpacing),
                    color = if (isDark) Color(0xFF374151) else Color(0xFFE5E7EB),
                    thickness = 0.5.dp
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    for ((id, text) in parsedData.footnoteDefinitions) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "[$id] ",
                                style = MaterialTheme.typography.bodySmall,
                                color = activeTheme.colors.primary,
                                fontWeight = FontWeight.Bold
                            )
                            com.amdui.ui.MarkdownTextView(
                                text = text,
                                variables = effectiveState.value,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }

        if (activeSheetPanel != null) {
            val currentSheet = activeSheetPanel!!
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val isDark = LocalIsDarkBackground.current

            ModalBottomSheet(
                onDismissRequest = { activeSheetPanel = null },
                sheetState = sheetState,
                containerColor = if (isDark) Color(0xFF1F2937) else Color.White,
                contentColor = if (isDark) Color.White else Color(0xFF111827),
                dragHandle = {
                    BottomSheetDefaults.DragHandle()
                }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 32.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = currentSheet.title.ifEmpty { "Details" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color.White else Color(0xFF111827)
                        )
                        TextButton(onClick = { activeSheetPanel = null }) {
                            Text(
                                text = "Done",
                                fontWeight = FontWeight.SemiBold,
                                color = theme?.colors?.primary ?: activeTheme.colors.primary
                            )
                        }
                    }
                    HorizontalDivider(
                        color = if (isDark) Color(0xFF374151) else Color(0xFFE5E7EB),
                        thickness = 0.5.dp
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        MarkdownView(
                            markdown = currentSheet.rawMarkdown,
                            state = effectiveState,
                            theme = theme,
                            blockStyles = blockStyles,
                            onAction = internalOnAction
                        )
                    }
                }
            }
        }

        if (activeAlertDialog != null) {
            val currentDialog = activeAlertDialog!!
            val isDark = LocalIsDarkBackground.current

            AlertDialog(
                onDismissRequest = { activeAlertDialog = null },
                title = if (currentDialog.title.isNotEmpty()) {
                    {
                        Text(
                            text = currentDialog.title,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color.White else Color(0xFF111827)
                        )
                    }
                } else null,
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                    ) {
                        MarkdownView(
                            markdown = currentDialog.rawMarkdown,
                            state = effectiveState,
                            theme = theme,
                            blockStyles = blockStyles,
                            onAction = internalOnAction
                        )
                    }
                },
                confirmButton = {},
                containerColor = if (isDark) Color(0xFF1F2937) else Color.White,
                titleContentColor = if (isDark) Color.White else Color(0xFF111827),
                textContentColor = if (isDark) Color.White else Color(0xFF111827)
            )
        }

        if (activePagePanel != null) {
            val currentPage = activePagePanel!!
            val isDark = LocalIsDarkBackground.current

            Dialog(
                onDismissRequest = { activePagePanel = null },
                properties = DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (isDark) Color(0xFF1F2937) else Color.White
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentPage.title.ifEmpty { "Details" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color.White else Color(0xFF111827)
                            )
                            TextButton(onClick = { activePagePanel = null }) {
                                Text(
                                    text = "Close",
                                    fontWeight = FontWeight.SemiBold,
                                    color = theme?.colors?.primary ?: activeTheme.colors.primary
                                )
                            }
                        }
                        HorizontalDivider(
                            color = if (isDark) Color(0xFF374151) else Color(0xFFE5E7EB),
                            thickness = 0.5.dp
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(20.dp)
                        ) {
                            MarkdownView(
                                markdown = currentPage.rawMarkdown,
                                state = effectiveState,
                                theme = theme,
                                blockStyles = blockStyles,
                                onAction = internalOnAction
                            )
                        }
                    }
                }
            }
        }

        // ActionSheet confirmationDialog modal
        if (activeActionSheetPanel != null) {
            val currentActionSheet = activeActionSheetPanel!!
            val isDark = LocalIsDarkBackground.current
            val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            ModalBottomSheet(
                onDismissRequest = { activeActionSheetPanel = null },
                sheetState = sheetState,
                containerColor = if (isDark) Color(0xFF1F2937) else Color.White,
                contentColor = if (isDark) Color.White else Color(0xFF111827),
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (currentActionSheet.title.isNotEmpty()) {
                        Text(
                            text = currentActionSheet.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color.White else Color(0xFF111827)
                        )
                    }

                    // Render inner actions or content
                    MarkdownView(
                        markdown = currentActionSheet.rawMarkdown,
                        state = effectiveState,
                        theme = theme,
                        blockStyles = blockStyles,
                        onAction = { action ->
                            activeActionSheetPanel = null
                            internalOnAction(action)
                        }
                    )

                    HorizontalDivider(
                        color = if (isDark) Color(0xFF374151) else Color(0xFFE5E7EB),
                        thickness = 0.5.dp
                    )

                    TextButton(
                        onClick = { activeActionSheetPanel = null },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Cancel",
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDark) Color(0xFF9CA3AF) else Color(0xFF4B5563)
                        )
                    }
                }
            }
        }

        // Interactive Footnote bottom sheet popover
        if (activeFootnote != null) {
            val (fnId, fnText) = activeFootnote!!
            val isDark = LocalIsDarkBackground.current
            val fnSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

            ModalBottomSheet(
                onDismissRequest = { activeFootnote = null },
                sheetState = fnSheetState,
                containerColor = if (isDark) Color(0xFF1F2937) else Color.White,
                contentColor = if (isDark) Color.White else Color(0xFF111827),
                dragHandle = { BottomSheetDefaults.DragHandle() }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .padding(bottom = 24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Footnote [$fnId]",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isDark) Color.White else Color(0xFF111827)
                        )
                        TextButton(onClick = { activeFootnote = null }) {
                            Text(
                                text = "Done",
                                fontWeight = FontWeight.SemiBold,
                                color = theme?.colors?.primary ?: activeTheme.colors.primary
                            )
                        }
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = if (isDark) Color(0xFF374151) else Color(0xFFE5E7EB),
                        thickness = 0.5.dp
                    )
                    com.amdui.ui.MarkdownTextView(
                        text = fnText.ifEmpty { "No definition provided." },
                        variables = effectiveState.value,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
    }

    val systemDark = isSystemInDarkTheme()
    val ambientTheme = LocalMarkdownTheme.current
    val resolvedTheme = when {
        theme != null -> theme
        systemDark && ambientTheme.colors.onSurface.luminance() <= 0.5f -> com.amdui.style.darkMarkdownTheme()
        else -> null
    }
    val isDarkBackground = (resolvedTheme ?: ambientTheme).colors.onSurface.luminance() > 0.5f

    CompositionLocalProvider(
        LocalIsDarkBackground provides isDarkBackground,
        LocalMarkdownPanels provides allPanels,
        LocalMarkdownBlockStyles provides (LocalMarkdownBlockStyles.current + blockStyles),
        com.amdui.ui.LocalInputErrors provides inputErrors,
        com.amdui.ui.LocalDocumentInputs provides documentInputs,
        com.amdui.ui.LocalDocumentRules provides parsedData.rules,
        com.amdui.ui.LocalMarkdownFootnotes provides parsedData.footnoteDefinitions,
        com.amdui.ui.LocalOnFootnoteClick provides { fnId ->
            activeFootnote = Pair(fnId, parsedData.footnoteDefinitions[fnId] ?: "")
        },
        com.amdui.ui.LocalOnAction provides internalOnAction,
        com.amdui.ui.LocalActionExecutorProvided provides true
    ) {

        if (resolvedTheme != null) {
            MarkdownThemeProvider(theme = resolvedTheme, isDark = isDarkBackground) {
                content()
            }
        } else {
            content()
        }
    }
}

/**
 * Recursively collects input default values and merges initial document variables into [targetState].
 */
fun seedDocumentVariablesAndInputDefaults(
    blocks: List<MarkdownBlockType>,
    initialVariables: Map<String, MarkdownVariable>,
    targetState: MutableMap<String, MarkdownVariable>
) {
    val inputIds = mutableSetOf<String>()
    val inputDefaults = mutableMapOf<String, MarkdownVariable>()

    fun collectInputs(list: List<MarkdownBlockType>) {
        for (b in list) {
            when (b) {
                is MarkdownBlockType.InputBlock -> {
                    inputIds.add(b.input.id)
                    inputIds.add(b.input.inputId)
                    b.input.defaultValue?.let { defVal ->
                        if (!inputDefaults.containsKey(b.input.id)) {
                            inputDefaults[b.input.id] = defVal
                        }
                        if (!inputDefaults.containsKey(b.input.inputId)) {
                            inputDefaults[b.input.inputId] = defVal
                        }
                    }
                }
                is MarkdownBlockType.GroupBlock -> collectInputs(b.children)
                is MarkdownBlockType.ConditionalBlock -> {
                    collectInputs(b.trueChildren)
                    collectInputs(b.elseChildren)
                }
                is MarkdownBlockType.SwitchBlock -> {
                    b.branches.forEach { collectInputs(it.children) }
                    collectInputs(b.defaultChildren)
                }
                is MarkdownBlockType.AccordionBlock -> collectInputs(b.children)
                is MarkdownBlockType.BlockquoteBlock -> collectInputs(b.children)
                is MarkdownBlockType.ListBlock -> b.items.forEach { collectInputs(it.content) }
                is MarkdownBlockType.ListItemBlock -> collectInputs(b.content)
                is MarkdownBlockType.LoopBlock -> collectInputs(b.templateChildren)
                else -> {}
            }
        }
    }
    collectInputs(blocks)

    for ((k, v) in initialVariables) {
        if (!targetState.containsKey(k)) {
            targetState[k] = v
        }
    }

    for ((k, defVal) in inputDefaults) {
        if (!targetState.containsKey(k)) {
            targetState[k] = defVal
        }
    }
}

private data class ParsedMarkdownResult(
    val blocks: List<MarkdownBlockType>,
    val initialVariables: Map<String, MarkdownVariable>,
    val panelDefinitions: Map<String, MarkdownSAXParser.PanelData> = emptyMap(),
    val rules: List<com.amdui.entity.MarkdownRule> = emptyList(),
    val footnoteDefinitions: Map<String, String> = emptyMap()
)

