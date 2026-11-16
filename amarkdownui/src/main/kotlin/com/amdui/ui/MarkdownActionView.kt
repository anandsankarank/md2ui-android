package com.amdui.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownVariable
import com.amdui.entity.toCellModel
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownTheme

/**
 * Action button composable supporting all action styles and triggers (ADR 011).
 */
@Composable
fun MarkdownActionView(
    action: MarkdownAction,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null,
    onAction: ((MarkdownAction) -> Unit)? = null
) {
    val theme = LocalMarkdownTheme.current
    val isDarkBg = LocalIsDarkBackground.current || theme.colors.onSurface.luminance() > 0.5f

    val isFull = action.attributes["full"] == "true"
    val disabledAttr = action.attributes["disabled"]
    val isDisabled = when {
        disabledAttr == "true" -> true
        disabledAttr == "false" -> false
        action.attributes["enabled"] == "false" -> true
        disabledAttr != null && disabledAttr.isNotEmpty() -> {
            try {
                com.amdui.parser.MarkdownRuleExprParser.parse(disabledAttr).evaluate(state?.value ?: emptyMap())
            } catch (_: Exception) { false }
        }
        else -> false
    }

    val baseModifier = if (isFull) {
        modifier.fillMaxWidth().heightIn(min = 44.dp)
    } else {
        modifier.heightIn(min = 40.dp)
    }

    val inputErrors = LocalInputErrors.current
    val documentInputs = LocalDocumentInputs.current
    val documentRules = LocalDocumentRules.current
    val actionExecutorProvided = LocalActionExecutorProvided.current
    val effectiveOnAction = onAction ?: LocalOnAction.current
    val uriHandler = androidx.compose.ui.platform.LocalUriHandler.current

    val handleClick: () -> Unit = {
        if (actionExecutorProvided && effectiveOnAction != null) {
            effectiveOnAction.invoke(action)
        } else {
            var shouldProceed = true
            var snapshotValues: Map<String, MarkdownVariable>? = null
            state?.let { stateHolder ->
                val current = stateHolder.value.toMutableMap()
                val success = executeActionTrigger(
                    trigger = action.trigger,
                    state = current,
                    documentInputs = documentInputs,
                    documentRules = documentRules,
                    inputErrors = inputErrors
                )
                if (success) {
                    stateHolder.value = current
                    snapshotValues = current.toMap()
                } else {
                    shouldProceed = false
                }
            }

            if (shouldProceed) {
                for (openUrl in MarkdownAction.Trigger.findAllOpenUrls(action.trigger)) {
                    try {
                        uriHandler.openUri(openUrl.url)
                    } catch (_: Exception) {}
                }
                val submits = MarkdownAction.Trigger.findAllSubmits(action.trigger)
                val dispatchedAction = if (submits.isNotEmpty() && snapshotValues != null) {
                    action.copy(submittedValues = snapshotValues)
                } else {
                    action
                }
                effectiveOnAction?.invoke(dispatchedAction)
            }
        }
    }


    val variables = state?.value ?: emptyMap()
    val rawLabel = action.label.trim()
    val resolvedLabel = sanitizePlatformSymbols(resolveInterpolation(rawLabel, variables))

    val isInsideTable = LocalIsInsideTableView.current
    val isChevron = action.style is MarkdownAction.Style.Chevron || isInsideTable || action.attributes.containsKey("chevron")

    if (isChevron) {
        val cell = action.toCellModel(resolvedLabel)
        val fgColor = if (isDarkBg) Color.White else theme.colors.onSurface
        val subtitleColor = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary

        Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = !isDisabled) { handleClick() }
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!cell.icon.isNullOrEmpty()) {
                Text(
                    text = cell.icon,
                    fontSize = 20.sp,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = parseInlineMarkdown(cell.title, theme.colors.primary, theme.colors.codeBackground, theme.colors.codeText),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = fgColor
                )
                if (!cell.subtitle.isNullOrEmpty()) {
                    Text(
                        text = parseInlineMarkdown(cell.subtitle, theme.colors.primary, theme.colors.codeBackground, theme.colors.codeText),
                        fontSize = 13.sp,
                        color = subtitleColor
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = if (isDarkBg) Color.White.copy(alpha = 0.4f) else theme.colors.onSurfaceSecondary.copy(alpha = 0.6f)
            )
        }
        return
    }

    if (action.style is MarkdownAction.Style.Processing) {
        OutlinedButton(
            onClick = handleClick,
            modifier = baseModifier,
            enabled = false,
            shape = CircleShape,
            border = BorderStroke(1.5.dp, if (isDarkBg) Color.White.copy(alpha = 0.45f) else theme.colors.primary.copy(alpha = 0.25f)),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = if (isDarkBg) Color.White.copy(alpha = 0.12f) else theme.colors.primary.copy(alpha = 0.06f),
                disabledContainerColor = if (isDarkBg) Color.White.copy(alpha = 0.12f) else theme.colors.primary.copy(alpha = 0.06f)
            )
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = if (isDarkBg) Color.White else theme.colors.primary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = parseInlineMarkdown(resolvedLabel, theme.colors.primary, theme.colors.codeBackground, theme.colors.codeText),
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = if (isDarkBg) Color.White else theme.colors.onSurface
            )
        }
        return
    }

    val inlineLabel = parseInlineMarkdown(resolvedLabel, theme.colors.primary, theme.colors.codeBackground, theme.colors.codeText)

    when (val style = action.style) {
        MarkdownAction.Style.Primary -> {
            Button(
                onClick = handleClick,
                modifier = baseModifier,
                enabled = !isDisabled,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDarkBg) Color.White else theme.colors.primary,
                    contentColor = if (isDarkBg) Color(0xFF1E3A8A) else Color.White
                )
            ) {
                Text(text = inlineLabel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
        MarkdownAction.Style.Secondary -> {
            FilledTonalButton(
                onClick = handleClick,
                modifier = baseModifier,
                enabled = !isDisabled,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (isDarkBg) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = if (isDarkBg) Color.White else MaterialTheme.colorScheme.onSecondaryContainer
                )
            ) {
                Text(text = inlineLabel, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            }
        }
        MarkdownAction.Style.Destructive -> {
            Button(
                onClick = handleClick,
                modifier = baseModifier,
                enabled = !isDisabled,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(text = inlineLabel, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
        MarkdownAction.Style.Ghost, MarkdownAction.Style.Plain -> {
            val isDestructive = action.attributes.containsKey("destructive") || action.attributes.containsKey("delete")
            TextButton(
                onClick = handleClick,
                modifier = baseModifier,
                enabled = !isDisabled,
                shape = CircleShape,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = if (isDestructive) MaterialTheme.colorScheme.error else if (isDarkBg) Color.White else theme.colors.primary
                )
            ) {
                Text(text = inlineLabel, fontWeight = FontWeight.Medium, fontSize = 15.sp)
            }
        }
        is MarkdownAction.Style.Custom -> {
            if (style.name.equals("outline", ignoreCase = true)) {
                OutlinedButton(
                    onClick = handleClick,
                    modifier = baseModifier,
                    enabled = !isDisabled,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, if (isDarkBg) Color.White.copy(alpha = 0.35f) else theme.colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = if (isDarkBg) Color.White else theme.colors.onSurface
                    )
                ) {
                    Text(text = inlineLabel, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            } else if (style.name.equals("chip", ignoreCase = true)) {
                Button(
                    onClick = handleClick,
                    modifier = baseModifier,
                    enabled = !isDisabled,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDarkBg) Color.White.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isDarkBg) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                ) {
                    Text(text = inlineLabel, fontSize = 13.sp)
                }
            } else {
                Button(
                    onClick = handleClick,
                    modifier = baseModifier,
                    enabled = !isDisabled,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isDarkBg) Color.White else theme.colors.primary,
                        contentColor = if (isDarkBg) Color(0xFF1E3A8A) else Color.White
                    )
                ) {
                    Text(text = inlineLabel, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            }
        }
        MarkdownAction.Style.Chevron, MarkdownAction.Style.Processing -> {
            // Handled above
        }
    }
}

/**
 * Shared trigger execution engine for [MarkdownActionView] buttons, inline `[Label](action:...)` links,
 * and chart selection triggers.
 *
 * Returns `true` if execution succeeded (or no trigger was present), or `false` if form validation failed.
 */
fun executeActionTrigger(
    trigger: MarkdownAction.Trigger?,
    state: MutableMap<String, MarkdownVariable>,
    documentInputs: List<com.amdui.entity.MarkdownInput> = emptyList(),
    documentRules: List<com.amdui.entity.MarkdownRule> = emptyList(),
    inputErrors: MutableState<Map<String, String>>? = null,
    blocks: List<com.amdui.entity.MarkdownBlockType> = emptyList()
): Boolean {
    if (trigger == null) return true

    return when (trigger) {
        is MarkdownAction.Trigger.Composite -> {
            val stateTriggers = trigger.triggers.filter {
                it is MarkdownAction.Trigger.Set || it is MarkdownAction.Trigger.Toggle ||
                it is MarkdownAction.Trigger.Clear || it is MarkdownAction.Trigger.InsertItem ||
                it is MarkdownAction.Trigger.RemoveItem
            }
            val otherTriggers = trigger.triggers.filter { it !in stateTriggers }
            for (sub in stateTriggers) {
                if (!executeActionTrigger(sub, state, documentInputs, documentRules, inputErrors, blocks)) {
                    return false
                }
            }
            for (sub in otherTriggers) {
                if (!executeActionTrigger(sub, state, documentInputs, documentRules, inputErrors, blocks)) {
                    return false
                }
            }
            true
        }
        is MarkdownAction.Trigger.Submit -> {
            val errors = com.amdui.parser.MarkdownFormValidator.validate(
                variables = trigger.arguments,
                values = state,
                allInputs = documentInputs,
                documentRules = documentRules,
                blocks = blocks
            )
            if (errors.isNotEmpty()) {
                inputErrors?.value = errors
                false
            } else {
                inputErrors?.value = emptyMap()
                true
            }
        }
        is MarkdownAction.Trigger.InsertItem -> {
            com.amdui.parser.MarkdownArrayActionEngine.insertItem(trigger.arrayKey, trigger.payload, state)
            true
        }
        is MarkdownAction.Trigger.RemoveItem -> {
            com.amdui.parser.MarkdownArrayActionEngine.removeItem(trigger.arrayKey, trigger.match, state)
            true
        }
        is MarkdownAction.Trigger.Set -> {
            var rawVal = trigger.value.trim()
            if ((rawVal.startsWith("\"") && rawVal.endsWith("\"") && rawVal.length >= 2) ||
                (rawVal.startsWith("'") && rawVal.endsWith("'") && rawVal.length >= 2)) {
                rawVal = rawVal.substring(1, rawVal.length - 1)
            }
            if (rawVal.contains("{{") || rawVal.contains("\${")) {
                rawVal = com.amdui.parser.InlineMarkdownParser.resolveInterpolation(rawVal, state)
            }
            if (trigger.key.contains('[') && trigger.key.contains(']')) {
                com.amdui.parser.MarkdownArrayActionEngine.updatePath(trigger.key, rawVal, false, state)
            } else if ((rawVal.startsWith("[") && rawVal.endsWith("]")) || (rawVal.startsWith("{") && rawVal.endsWith("}"))) {
                state[trigger.key] = com.amdui.parser.MarkdownArrayActionEngine.evaluatePayload(rawVal, state)
            } else {
                val evaluatedVar = com.amdui.parser.MarkdownArithmeticEvaluator.evaluateVariable(rawVal, state)
                if (evaluatedVar != null) {
                    state[trigger.key] = evaluatedVar
                } else {
                    val evalNum = com.amdui.parser.MarkdownArithmeticEvaluator.evaluate(rawVal, state)
                    if (evalNum != null) {
                        state[trigger.key] = MarkdownVariable.NumberVal(evalNum)
                    } else if (rawVal.contains(',') && !rawVal.startsWith("\"") && !rawVal.startsWith("'")) {
                        val items = rawVal.split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
                        state[trigger.key] = MarkdownVariable.ArrayVal(items.map { MarkdownVariable.StringVal(it) })
                    } else {
                        state[trigger.key] = MarkdownVariable.from(rawVal)
                    }
                }
            }
            true
        }
        is MarkdownAction.Trigger.Toggle -> {
            if (trigger.key.contains('[') && trigger.key.contains(']')) {
                com.amdui.parser.MarkdownArrayActionEngine.updatePath(trigger.key, null, true, state)
            } else {
                val existing = state[trigger.key]
                val nextVal = if (existing is MarkdownVariable.BoolVal) !existing.value else true
                state[trigger.key] = MarkdownVariable.BoolVal(nextVal)
            }
            true
        }
        is MarkdownAction.Trigger.Clear -> {
            state.remove(trigger.key)
            true
        }
        else -> true
    }
}
