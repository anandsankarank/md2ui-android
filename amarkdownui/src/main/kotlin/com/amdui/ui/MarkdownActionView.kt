package com.amdui.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownVariable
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

    val handleClick: () -> Unit = {
        var shouldProceed = true
        // Handle built-in variable mutations
        state?.let { stateHolder ->
            val current = stateHolder.value.toMutableMap()

            fun executeTrigger(trigger: MarkdownAction.Trigger): Boolean {
                when (trigger) {
                    is MarkdownAction.Trigger.Composite -> {
                        for (sub in trigger.triggers) {
                            if (!executeTrigger(sub)) return false
                        }
                        return true
                    }
                    is MarkdownAction.Trigger.Submit -> {
                        val errors = com.amdui.parser.MarkdownFormValidator.validate(
                            variables = trigger.arguments,
                            values = current,
                            allInputs = documentInputs
                        )
                        if (errors.isNotEmpty()) {
                            inputErrors.value = errors
                            return false
                        }
                        inputErrors.value = emptyMap()
                        return true
                    }
                    is MarkdownAction.Trigger.InsertItem -> {
                        com.amdui.parser.MarkdownArrayActionEngine.insertItem(trigger.arrayKey, trigger.payload, current)
                        return true
                    }
                    is MarkdownAction.Trigger.RemoveItem -> {
                        com.amdui.parser.MarkdownArrayActionEngine.removeItem(trigger.arrayKey, trigger.match, current)
                        return true
                    }
                    is MarkdownAction.Trigger.Set -> {
                        val rawVal = trigger.value.trim()
                        if (trigger.key.contains('[') && trigger.key.contains(']')) {
                            com.amdui.parser.MarkdownArrayActionEngine.updatePath(trigger.key, rawVal, false, current)
                        } else {
                            val plusMatch = Regex("""^([\w$@.]+)\s*\+\s*([\d.]+)$""").matchEntire(rawVal)
                            val minusMatch = Regex("""^([\w$@.]+)\s*-\s*([\d.]+)$""").matchEntire(rawVal)
                            if (plusMatch != null) {
                                val varName = plusMatch.groupValues[1]
                                val addend = plusMatch.groupValues[2].toDouble()
                                val currentNum = current[varName]?.asNumber() ?: 0.0
                                current[trigger.key] = MarkdownVariable.NumberVal(currentNum + addend)
                            } else if (minusMatch != null) {
                                val varName = minusMatch.groupValues[1]
                                val subtrahend = minusMatch.groupValues[2].toDouble()
                                val currentNum = current[varName]?.asNumber() ?: 0.0
                                current[trigger.key] = MarkdownVariable.NumberVal(currentNum - subtrahend)
                            } else if (rawVal.startsWith("[") && rawVal.endsWith("]")) {
                                current[trigger.key] = com.amdui.parser.MarkdownArrayActionEngine.evaluatePayload(rawVal, current)
                            } else if (rawVal.contains(',')) {
                                val items = rawVal.split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
                                current[trigger.key] = MarkdownVariable.ArrayVal(items.map { MarkdownVariable.StringVal(it) })
                            } else {
                                current[trigger.key] = MarkdownVariable.from(rawVal)
                            }
                        }
                        return true
                    }
                    is MarkdownAction.Trigger.Toggle -> {
                        if (trigger.key.contains('[') && trigger.key.contains(']')) {
                            com.amdui.parser.MarkdownArrayActionEngine.updatePath(trigger.key, null, true, current)
                        } else {
                            val existing = current[trigger.key]
                            val nextVal = if (existing is MarkdownVariable.BoolVal) !existing.value else true
                            current[trigger.key] = MarkdownVariable.BoolVal(nextVal)
                        }
                        return true
                    }
                    is MarkdownAction.Trigger.Clear -> {
                        current.remove(trigger.key)
                        return true
                    }
                    else -> return true
                }
            }

            val success = action.trigger?.let { executeTrigger(it) } ?: true
            if (success) {
                stateHolder.value = current
            } else {
                shouldProceed = false
            }
        }

        if (shouldProceed) {
            onAction?.invoke(action)
        }
    }


    val labelText = action.label.trim().removeSurrounding("**").trim()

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
                Text(text = labelText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
                Text(text = labelText, fontWeight = FontWeight.Medium, fontSize = 15.sp)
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
                Text(text = labelText, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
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
                Text(text = labelText, fontWeight = FontWeight.Medium, fontSize = 15.sp)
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
                    Text(text = labelText, fontWeight = FontWeight.Medium, fontSize = 15.sp)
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
                    Text(text = labelText, fontSize = 13.sp)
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
                    Text(text = labelText, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                }
            }
        }
    }
}
