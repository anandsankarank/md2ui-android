package com.amdui.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownVariable
import com.amdui.style.LocalIsDarkBackground
import com.amdui.style.LocalMarkdownTheme

/**
 * Interactive form input composable with two-way state binding (ADR 012).
 */
@Composable
fun MarkdownInputView(
    input: MarkdownInput,
    modifier: Modifier = Modifier,
    state: MutableState<Map<String, MarkdownVariable>>? = null
) {
    val theme = LocalMarkdownTheme.current
    val isDarkBg = LocalIsDarkBackground.current || theme.colors.onSurface.luminance() > 0.5f

    val inputErrors = LocalInputErrors.current
    val errorKey = input.attributes["group"] ?: input.id
    val errorMessage = inputErrors.value[errorKey] ?: inputErrors.value[input.id]
    val isError = !errorMessage.isNullOrEmpty()

    val currentValue = state?.value?.get(input.id)
        ?: state?.value?.get(input.inputId)
        ?: (if (input.id.contains('[') && input.id.contains(']')) com.amdui.parser.MarkdownArrayActionEngine.resolvePath(input.id, state?.value ?: emptyMap()) else null)
        ?: input.defaultValue
    val isInputDisabled = input.isDisabled
    val isChipItem = (input.type == MarkdownInput.InputType.Selections || input.type == MarkdownInput.InputType.SingleSelection) && input.options.isEmpty()
    val isFull = input.attributes["full"] == "true"

    val containerModifier = if (isChipItem && !isFull) modifier else modifier.fillMaxWidth()

    val textFieldColors = if (isDarkBg) {
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            disabledTextColor = Color.White.copy(alpha = 0.38f),
            errorTextColor = Color.White,
            focusedPlaceholderColor = Color.White.copy(alpha = 0.65f),
            unfocusedPlaceholderColor = Color.White.copy(alpha = 0.65f),
            disabledPlaceholderColor = Color.White.copy(alpha = 0.38f),
            errorPlaceholderColor = Color.White.copy(alpha = 0.65f),
            focusedBorderColor = theme.colors.primary,
            unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
            disabledBorderColor = Color.White.copy(alpha = 0.15f),
            errorBorderColor = theme.colors.negativeBorder,
            cursorColor = theme.colors.primary,
            errorCursorColor = theme.colors.negativeBorder,
            focusedContainerColor = Color.White.copy(alpha = 0.08f),
            unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
            disabledContainerColor = Color.White.copy(alpha = 0.04f),
            errorContainerColor = Color.White.copy(alpha = 0.08f)
        )
    } else {
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = theme.colors.onSurface,
            unfocusedTextColor = theme.colors.onSurface,
            disabledTextColor = theme.colors.onSurface.copy(alpha = 0.38f),
            errorTextColor = theme.colors.onSurface,
            focusedPlaceholderColor = theme.colors.onSurfaceSecondary.copy(alpha = 0.7f),
            unfocusedPlaceholderColor = theme.colors.onSurfaceSecondary.copy(alpha = 0.7f),
            disabledPlaceholderColor = theme.colors.onSurfaceSecondary.copy(alpha = 0.38f),
            errorPlaceholderColor = theme.colors.onSurfaceSecondary.copy(alpha = 0.7f),
            focusedBorderColor = theme.colors.primary,
            unfocusedBorderColor = theme.colors.border,
            disabledBorderColor = theme.colors.border.copy(alpha = 0.5f),
            errorBorderColor = theme.colors.negativeBorder,
            cursorColor = theme.colors.primary,
            errorCursorColor = theme.colors.negativeBorder,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            errorContainerColor = Color.Transparent
        )
    }

    Column(modifier = containerModifier) {
        if (!input.label.isNullOrEmpty() && input.type != MarkdownInput.InputType.Toggle && !isChipItem) {
            MarkdownTextView(
                text = input.label + if (input.isRequired) " *" else "",
                variables = state?.value ?: emptyMap(),
                modifier = Modifier.padding(bottom = 4.dp)
            )
        }

        when (input.type) {
            MarkdownInput.InputType.Text,
            MarkdownInput.InputType.Email,
            MarkdownInput.InputType.Phone,
            MarkdownInput.InputType.Password,
            MarkdownInput.InputType.Number -> {
                val textValue = when (currentValue) {
                    is MarkdownVariable.StringVal -> currentValue.value
                    is MarkdownVariable.NumberVal -> currentValue.value.toString()
                    else -> ""
                }

                val keyboardType = when (input.type) {
                    MarkdownInput.InputType.Email -> KeyboardType.Email
                    MarkdownInput.InputType.Phone -> KeyboardType.Phone
                    MarkdownInput.InputType.Password -> KeyboardType.Password
                    MarkdownInput.InputType.Number -> KeyboardType.Number
                    else -> KeyboardType.Text
                }

                val visualTransformation = if (input.isSecure || input.type == MarkdownInput.InputType.Password) {
                    PasswordVisualTransformation()
                } else {
                    VisualTransformation.None
                }

                OutlinedTextField(
                    value = textValue,
                    enabled = !isInputDisabled,
                    onValueChange = { newText ->
                        if (inputErrors.value.isNotEmpty()) {
                            inputErrors.value = inputErrors.value - errorKey - input.id
                        }
                        state?.let { holder ->
                            val map = holder.value.toMutableMap()
                            if (input.type == MarkdownInput.InputType.Number) {
                                val num = newText.toDoubleOrNull() ?: 0.0
                                map[input.id] = MarkdownVariable.NumberVal(num)
                            } else {
                                map[input.id] = MarkdownVariable.StringVal(newText)
                            }
                            if (input.id.contains('[') && input.id.contains(']')) {
                                com.amdui.parser.MarkdownArrayActionEngine.updatePath(input.id, newText, false, map)
                            }
                            holder.value = map
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    isError = isError,
                    textStyle = LocalTextStyle.current.copy(
                        color = if (isDarkBg) Color.White else theme.colors.onSurface
                    ),
                    placeholder = input.placeholder?.let { placeholderText ->
                        {
                            Text(
                                text = placeholderText,
                                color = if (isDarkBg) Color.White.copy(alpha = 0.65f) else theme.colors.onSurfaceSecondary.copy(alpha = 0.7f)
                            )
                        }
                    },
                    supportingText = if (isError) {
                        {
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        input.helperNotes?.takeIf { it.isNotEmpty() }?.let { notes ->
                            {
                                MarkdownTextView(
                                    text = notes,
                                    variables = state?.value ?: emptyMap(),
                                    color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary
                                )
                            }
                        }
                    },
                    colors = textFieldColors,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                    visualTransformation = visualTransformation
                )
            }

            MarkdownInput.InputType.TextArea -> {
                val textValue = (currentValue as? MarkdownVariable.StringVal)?.value ?: ""
                OutlinedTextField(
                    value = textValue,
                    enabled = !isInputDisabled,
                    onValueChange = { newText ->
                        if (inputErrors.value.isNotEmpty()) {
                            inputErrors.value = inputErrors.value - errorKey - input.id
                        }
                        state?.let { holder ->
                            val map = holder.value.toMutableMap()
                            map[input.id] = MarkdownVariable.StringVal(newText)
                            holder.value = map
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    isError = isError,
                    textStyle = LocalTextStyle.current.copy(
                        color = if (isDarkBg) Color.White else theme.colors.onSurface
                    ),
                    placeholder = input.placeholder?.let { placeholderText ->
                        {
                            Text(
                                text = placeholderText,
                                color = if (isDarkBg) Color.White.copy(alpha = 0.65f) else theme.colors.onSurfaceSecondary.copy(alpha = 0.7f)
                            )
                        }
                    },
                    supportingText = if (isError) {
                        {
                            Text(
                                text = errorMessage!!,
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        input.helperNotes?.takeIf { it.isNotEmpty() }?.let { notes ->
                            {
                                MarkdownTextView(
                                    text = notes,
                                    variables = state?.value ?: emptyMap(),
                                    color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary
                                )
                            }
                        }
                    },
                    colors = textFieldColors,
                    minLines = 3,
                    maxLines = 6
                )
            }

            MarkdownInput.InputType.Toggle -> {
                val isChecked = (currentValue as? MarkdownVariable.BoolVal)?.value ?: false
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MarkdownTextView(
                            text = (input.label ?: "") + if (input.isRequired && !input.label.isNullOrEmpty()) " *" else "",
                            variables = state?.value ?: emptyMap(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (isDarkBg) Color.White else theme.colors.onSurface,
                            modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                        )
                        Switch(
                            checked = isChecked,
                            enabled = !isInputDisabled,
                            onCheckedChange = { nextChecked ->
                                if (inputErrors.value.isNotEmpty()) {
                                    inputErrors.value = inputErrors.value - errorKey - input.id
                                }
                                state?.let { holder ->
                                    val map = holder.value.toMutableMap()
                                    map[input.id] = MarkdownVariable.BoolVal(nextChecked)
                                    if (input.id.contains('[') && input.id.contains(']')) {
                                        com.amdui.parser.MarkdownArrayActionEngine.updatePath(input.id, nextChecked.toString(), false, map)
                                    }
                                    holder.value = map
                                }
                            }
                        )
                    }
                    if (isError) {
                        Text(
                            text = errorMessage!!,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                        )
                    }
                    if (!input.helperNotes.isNullOrEmpty()) {
                        MarkdownTextView(
                            text = input.helperNotes,
                            variables = state?.value ?: emptyMap(),
                            color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            MarkdownInput.InputType.Slider -> {
                val minVal = (input.min ?: 0.0).toFloat()
                val maxVal = (input.max ?: 100.0).toFloat()
                val rawVal = (currentValue as? MarkdownVariable.NumberVal)?.value?.toFloat() ?: minVal
                val clamped = rawVal.coerceIn(minVal, maxVal)

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Slider(
                        value = clamped,
                        enabled = !isInputDisabled,
                        onValueChange = { newVal ->
                            state?.let { holder ->
                                val map = holder.value.toMutableMap()
                                map[input.id] = MarkdownVariable.NumberVal(newVal.toDouble())
                                holder.value = map
                            }
                        },
                        valueRange = minVal..maxVal,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = clamped.toInt().toString(),
                        fontSize = 13.sp,
                        color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary
                    )
                }
            }

            MarkdownInput.InputType.SingleSelection -> {
                if (input.options.isEmpty()) {
                    val groupName = input.attributes["group"] ?: input.id
                    val isSelected = (state?.value?.get(groupName) as? MarkdownVariable.StringVal)?.value == input.id
                    val isCard = input.attributes["style"] == "card"

                    if (isCard) {
                        OutlinedCard(
                            onClick = {
                                if (inputErrors.value.isNotEmpty()) {
                                    inputErrors.value = inputErrors.value - groupName - input.id
                                }
                                state?.let { holder ->
                                    val map = holder.value.toMutableMap()
                                    map[groupName] = MarkdownVariable.StringVal(input.id)
                                    holder.value = map
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected) {
                                    if (isDarkBg) theme.colors.primary.copy(alpha = 0.2f) else theme.colors.primary.copy(alpha = 0.08f)
                                } else {
                                    if (isDarkBg) Color.White.copy(alpha = 0.06f) else theme.colors.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isSelected || isError) 2.dp else 1.dp,
                                color = if (isError) MaterialTheme.colorScheme.error else (if (isSelected) theme.colors.primary else (if (isDarkBg) Color.White.copy(alpha = 0.25f) else theme.colors.border))
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null,
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = if (isError) MaterialTheme.colorScheme.error else theme.colors.primary,
                                        unselectedColor = if (isError) MaterialTheme.colorScheme.error else (if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary)
                                    )
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                MarkdownTextView(
                                    text = input.label ?: input.id,
                                    variables = state?.value ?: emptyMap(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (inputErrors.value.isNotEmpty()) {
                                    inputErrors.value = inputErrors.value - groupName - input.id
                                }
                                state?.let { holder ->
                                    val map = holder.value.toMutableMap()
                                    map[groupName] = MarkdownVariable.StringVal(input.id)
                                    holder.value = map
                                }
                            },
                            modifier = Modifier,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = if (isDarkBg) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                                labelColor = if (isDarkBg) Color.White else theme.colors.onSurface,
                                selectedContainerColor = if (isDarkBg) theme.colors.primary.copy(alpha = 0.35f) else theme.colors.primary.copy(alpha = 0.12f),
                                selectedLabelColor = if (isDarkBg) Color.White else theme.colors.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isError) MaterialTheme.colorScheme.error else (if (isDarkBg) Color.White.copy(alpha = 0.3f) else theme.colors.border),
                                selectedBorderColor = if (isError) MaterialTheme.colorScheme.error else theme.colors.primary
                            ),
                            label = {
                                MarkdownTextView(
                                    text = input.label ?: input.id,
                                    variables = state?.value ?: emptyMap()
                                )
                            }
                        )
                    }
                } else {
                    val selectedId = (currentValue as? MarkdownVariable.StringVal)?.value ?: ""
                    Column {
                        for (opt in input.options) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        state?.let { holder ->
                                            val map = holder.value.toMutableMap()
                                            map[input.id] = MarkdownVariable.StringVal(opt.id)
                                            holder.value = map
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = opt.id == selectedId,
                                    onClick = {
                                        state?.let { holder ->
                                            val map = holder.value.toMutableMap()
                                            map[input.id] = MarkdownVariable.StringVal(opt.id)
                                            holder.value = map
                                        }
                                    },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = theme.colors.primary,
                                        unselectedColor = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                MarkdownTextView(text = opt.label, variables = state?.value ?: emptyMap())
                            }
                        }
                    }
                }
            }

            MarkdownInput.InputType.Selections -> {
                if (input.options.isEmpty()) {
                    val groupName = input.attributes["group"] ?: input.id
                    val groupVal = state?.value?.get(groupName)
                    val isSelected = when (groupVal) {
                        is MarkdownVariable.ArrayVal -> groupVal.items.any { it.asString() == input.id }
                        is MarkdownVariable.StringVal -> groupVal.value == input.id
                        else -> false
                    }
                    val isCard = input.attributes["style"] == "card"
                    val isFull = input.attributes["full"] == "true"

                    val toggleSelection: () -> Unit = {
                        state?.let { holder ->
                            val map = holder.value.toMutableMap()
                            val curGroup = map[groupName]
                            val curList = when (curGroup) {
                                is MarkdownVariable.ArrayVal -> curGroup.items.map { it.asString() }.toMutableList()
                                is MarkdownVariable.StringVal -> if (curGroup.value.isNotEmpty()) mutableListOf(curGroup.value) else mutableListOf()
                                else -> mutableListOf()
                            }
                            if (isSelected) {
                                curList.remove(input.id)
                            } else {
                                if (!curList.contains(input.id)) curList.add(input.id)
                            }
                            map[groupName] = MarkdownVariable.ArrayVal(curList.map { MarkdownVariable.StringVal(it) })
                            holder.value = map
                        }
                    }

                    if (isCard && isFull) {
                        OutlinedCard(
                            onClick = toggleSelection,
                            modifier = modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected) {
                                    if (isDarkBg) theme.colors.primary.copy(alpha = 0.2f) else theme.colors.primary.copy(alpha = 0.08f)
                                } else {
                                    if (isDarkBg) Color.White.copy(alpha = 0.06f) else theme.colors.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) theme.colors.primary else (if (isDarkBg) Color.White.copy(alpha = 0.25f) else theme.colors.border)
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = theme.colors.primary,
                                        uncheckedColor = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                MarkdownTextView(
                                    text = input.label ?: input.id,
                                    variables = state?.value ?: emptyMap(),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else if (isCard) {
                        OutlinedCard(
                            onClick = toggleSelection,
                            modifier = modifier.heightIn(min = 40.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected) {
                                    if (isDarkBg) theme.colors.primary.copy(alpha = 0.25f) else theme.colors.primary.copy(alpha = 0.12f)
                                } else {
                                    if (isDarkBg) Color.White.copy(alpha = 0.06f) else theme.colors.surface
                                }
                            ),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) theme.colors.primary else (if (isDarkBg) Color.White.copy(alpha = 0.25f) else theme.colors.border)
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                MarkdownTextView(
                                    text = input.label ?: input.id,
                                    variables = state?.value ?: emptyMap(),
                                    color = if (isSelected) theme.colors.primary else (if (isDarkBg) Color.White else theme.colors.onSurface)
                                )
                            }
                        }
                    } else {
                        FilterChip(
                            selected = isSelected,
                            onClick = toggleSelection,
                            modifier = Modifier,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = if (isDarkBg) Color.White.copy(alpha = 0.08f) else Color.Transparent,
                                labelColor = if (isDarkBg) Color.White else theme.colors.onSurface,
                                selectedContainerColor = if (isDarkBg) theme.colors.primary.copy(alpha = 0.35f) else theme.colors.primary.copy(alpha = 0.12f),
                                selectedLabelColor = if (isDarkBg) Color.White else theme.colors.primary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isDarkBg) Color.White.copy(alpha = 0.3f) else theme.colors.border,
                                selectedBorderColor = theme.colors.primary
                            ),
                            label = {
                                MarkdownTextView(
                                    text = input.label ?: input.id,
                                    variables = state?.value ?: emptyMap()
                                )
                            }
                        )
                    }
                } else {
                    val selectedList = when (currentValue) {
                        is MarkdownVariable.ArrayVal -> currentValue.items.mapNotNull { (it as? MarkdownVariable.StringVal)?.value }
                        else -> emptyList()
                    }

                    Column {
                        for (opt in input.options) {
                            val isSelected = opt.id in selectedList
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        state?.let { holder ->
                                            val map = holder.value.toMutableMap()
                                            val updated = if (isSelected) {
                                                selectedList.filter { it != opt.id }
                                            } else {
                                                selectedList + opt.id
                                            }
                                            map[input.id] = MarkdownVariable.ArrayVal(updated.map { MarkdownVariable.StringVal(it) })
                                            holder.value = map
                                        }
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isSelected,
                                    onCheckedChange = { checked ->
                                        state?.let { holder ->
                                            val map = holder.value.toMutableMap()
                                            val updated = if (checked) {
                                                selectedList + opt.id
                                            } else {
                                                selectedList.filter { it != opt.id }
                                            }
                                            map[input.id] = MarkdownVariable.ArrayVal(updated.map { MarkdownVariable.StringVal(it) })
                                            holder.value = map
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = theme.colors.primary,
                                        uncheckedColor = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                MarkdownTextView(text = opt.label, variables = state?.value ?: emptyMap())
                            }
                        }
                    }
                }
            }

            MarkdownInput.InputType.DatePicker -> {
                val dateStr = (currentValue as? MarkdownVariable.StringVal)?.value ?: ""
                OutlinedTextField(
                    value = dateStr,
                    onValueChange = { newDate ->
                        state?.let { holder ->
                            val map = holder.value.toMutableMap()
                            map[input.id] = MarkdownVariable.StringVal(newDate)
                            holder.value = map
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    textStyle = LocalTextStyle.current.copy(
                        color = if (isDarkBg) Color.White else theme.colors.onSurface
                    ),
                    placeholder = {
                        Text(
                            text = "YYYY-MM-DD",
                            color = if (isDarkBg) Color.White.copy(alpha = 0.65f) else theme.colors.onSurfaceSecondary.copy(alpha = 0.7f)
                        )
                    },
                    supportingText = input.helperNotes?.takeIf { it.isNotEmpty() }?.let { notes ->
                        {
                            MarkdownTextView(
                                text = notes,
                                variables = state?.value ?: emptyMap(),
                                color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary
                            )
                        }
                    },
                    colors = textFieldColors
                )
            }

            MarkdownInput.InputType.Segmented -> {
                val currentStr = (currentValue as? MarkdownVariable.StringVal)?.value ?: ""
                val options = input.options
                if (options.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isDarkBg) Color(0xFF374151) else theme.colors.surfaceVariant.copy(alpha = 0.5f))
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        for (opt in options) {
                            val isSelected = opt.id == currentStr
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) theme.colors.primary else Color.Transparent
                                    )
                                    .clickable {
                                        state?.let { holder ->
                                            val map = holder.value.toMutableMap()
                                            map[input.inputId] = MarkdownVariable.StringVal(opt.id)
                                            holder.value = map
                                        }
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = opt.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSelected) Color.White else if (isDarkBg) Color.White else theme.colors.onSurface
                                )
                            }
                        }
                    }
                }
            }

            MarkdownInput.InputType.Progress -> {
                val numVal = (currentValue as? MarkdownVariable.NumberVal)?.value
                    ?: (currentValue as? MarkdownVariable.StringVal)?.value?.toDoubleOrNull()
                    ?: input.min ?: 0.0
                val minVal = input.min ?: 0.0
                val maxVal = input.max ?: 100.0

                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(java.util.Locale.US, "%.0f", numVal),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.0f", maxVal),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isDarkBg) Color.White.copy(alpha = 0.7f) else theme.colors.onSurfaceSecondary
                        )
                    }
                    Slider(
                        value = numVal.toFloat().coerceIn(minVal.toFloat(), maxVal.toFloat()),
                        onValueChange = { newVal ->
                            state?.let { holder ->
                                val map = holder.value.toMutableMap()
                                map[input.inputId] = MarkdownVariable.NumberVal(newVal.toDouble())
                                holder.value = map
                            }
                        },
                        valueRange = minVal.toFloat()..maxVal.toFloat(),
                        steps = if ((input.step ?: 0.0) > 0.0) (((maxVal - minVal) / input.step!!).toInt() - 1).coerceAtLeast(0) else 0,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            MarkdownInput.InputType.SearchablePicker -> {
                val currentStr = (currentValue as? MarkdownVariable.StringVal)?.value ?: ""
                val selectedOption = input.options.find { it.id == currentStr }
                var isSheetOpen by remember { mutableStateOf(false) }
                var searchQuery by remember { mutableStateOf("") }

                OutlinedTextField(
                    value = selectedOption?.label ?: currentStr,
                    onValueChange = {},
                    readOnly = true,
                    enabled = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isSheetOpen = true },
                    shape = RoundedCornerShape(12.dp),
                    trailingIcon = {
                        IconButton(onClick = { isSheetOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.ArrowDropDown,
                                contentDescription = "Select option"
                            )
                        }
                    },
                    colors = textFieldColors,
                    placeholder = {
                        Text(
                            text = input.placeholder ?: "Select option...",
                            color = if (isDarkBg) Color.White.copy(alpha = 0.65f) else theme.colors.onSurfaceSecondary.copy(alpha = 0.7f)
                        )
                    }
                )

                if (isSheetOpen) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val filteredOptions = input.options.filter {
                        searchQuery.isEmpty() || it.label.contains(searchQuery, ignoreCase = true) || it.id.contains(searchQuery, ignoreCase = true)
                    }

                    ModalBottomSheet(
                        onDismissRequest = {
                            isSheetOpen = false
                            searchQuery = ""
                        },
                        sheetState = sheetState,
                        containerColor = if (isDarkBg) Color(0xFF1F2937) else Color.White,
                        contentColor = if (isDarkBg) Color.White else Color(0xFF111827)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                                .padding(bottom = 32.dp)
                        ) {
                            Text(
                                text = input.label ?: "Select Option",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search...") },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null)
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 350.dp)
                            ) {
                                items(filteredOptions) { opt ->
                                    val isSelected = opt.id == currentStr
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                state?.let { holder ->
                                                    val map = holder.value.toMutableMap()
                                                    map[input.inputId] = MarkdownVariable.StringVal(opt.id)
                                                    holder.value = map
                                                }
                                                isSheetOpen = false
                                                searchQuery = ""
                                            }
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = opt.label,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) theme.colors.primary else if (isDarkBg) Color.White else theme.colors.onSurface
                                            )
                                            if (!opt.subtitle.isNullOrEmpty()) {
                                                Text(
                                                    text = opt.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = theme.colors.onSurfaceSecondary
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = "Selected",
                                                tint = theme.colors.primary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        val notes = input.helperNotes
        val usesSupportingText = input.type in setOf(
            MarkdownInput.InputType.Text,
            MarkdownInput.InputType.Email,
            MarkdownInput.InputType.Phone,
            MarkdownInput.InputType.Password,
            MarkdownInput.InputType.Number,
            MarkdownInput.InputType.TextArea,
            MarkdownInput.InputType.Toggle,
            MarkdownInput.InputType.DatePicker,
            MarkdownInput.InputType.SearchablePicker
        )
        if (isError && !usesSupportingText && (input.validationRules.isNotEmpty() || !input.attributes.containsKey("group"))) {
            Text(
                text = errorMessage!!,
                color = MaterialTheme.colorScheme.error,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp)
            )
        }
        if (!notes.isNullOrEmpty() && !isChipItem && !usesSupportingText) {
            MarkdownTextView(
                text = notes,
                variables = state?.value ?: emptyMap(),
                color = if (isDarkBg) Color.White.copy(alpha = 0.75f) else theme.colors.onSurfaceSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}
