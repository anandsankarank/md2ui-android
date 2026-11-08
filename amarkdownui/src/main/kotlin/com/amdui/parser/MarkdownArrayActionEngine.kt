package com.amdui.parser

import com.amdui.entity.MarkdownVariable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object MarkdownArrayActionEngine {

    fun evaluatePayload(rawPayload: String, state: Map<String, MarkdownVariable>): MarkdownVariable {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return MarkdownVariable.StringVal("")

        // Object syntax: { key: val, ... }
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isEmpty()) return MarkdownVariable.ObjectVal(emptyMap())

            val pairs = splitTopLevel(inner, ',')
            val dict = mutableMapOf<String, MarkdownVariable>()

            for (pair in pairs) {
                val trimmedPair = pair.trim()
                if (trimmedPair.isEmpty()) continue

                val colonIdx = firstUnquotedColon(trimmedPair)
                if (colonIdx != -1) {
                    val key = trimmedPair.substring(0, colonIdx).trim().trim('"', '\'')
                    val valStr = trimmedPair.substring(colonIdx + 1).trim()
                    if (key.isNotEmpty()) {
                        dict[key] = evaluateSingleValue(valStr, state)
                    }
                }
            }
            if (dict.isEmpty()) {
                return MarkdownVariable.StringVal(trimmed)
            }
            return MarkdownVariable.ObjectVal(dict)
        }

        // Array syntax: [ val1, val2, ... ]
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isEmpty()) return MarkdownVariable.ArrayVal(emptyList())

            val items = splitTopLevel(inner, ',')
            val parsed = items.map { it.trim() }.filter { it.isNotEmpty() }.map { evaluatePayload(it, state) }
            return MarkdownVariable.ArrayVal(parsed)
        }

        return evaluateSingleValue(trimmed, state)
    }

    private fun evaluateSingleValue(token: String, state: Map<String, MarkdownVariable>): MarkdownVariable {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) return MarkdownVariable.StringVal("")

        if (trimmed.equals("UUID()", ignoreCase = true)) {
            return MarkdownVariable.StringVal(UUID.randomUUID().toString())
        }
        if (trimmed.equals("now()", ignoreCase = true)) {
            val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            return MarkdownVariable.StringVal(sdf.format(Date()))
        }
        if (trimmed.equals("true", ignoreCase = true)) {
            return MarkdownVariable.BoolVal(true)
        }
        if (trimmed.equals("false", ignoreCase = true)) {
            return MarkdownVariable.BoolVal(false)
        }

        if ((trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) ||
            (trimmed.startsWith("'") && trimmed.endsWith("'") && trimmed.length >= 2)) {
            val rawString = trimmed.substring(1, trimmed.length - 1)
            return MarkdownVariable.StringVal(interpolateVariables(rawString, state))
        }

        trimmed.toDoubleOrNull()?.let { return MarkdownVariable.NumberVal(it) }

        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
            return evaluatePayload(trimmed, state)
        }

        val stateKey = trimmed.removePrefix("$")
        val variable = state[stateKey] ?: state.entries.firstOrNull { it.key.equals(stateKey, ignoreCase = true) }?.value
        if (variable != null) {
            return variable
        }

        return MarkdownVariable.StringVal(trimmed)
    }

    private fun interpolateVariables(str: String, state: Map<String, MarkdownVariable>): String {
        val regex = Regex("""\$\{?([a-zA-Z0-9_.$@]+)\}?""")
        return regex.replace(str) { match ->
            val key = match.groupValues[1].removePrefix("$").removePrefix("@")
            state[key]?.asString() ?: match.value
        }
    }

    fun insertItem(
        into: String,
        payload: String,
        state: MutableMap<String, MarkdownVariable>
    ) {
        val newItem = evaluatePayload(payload, state)

        when (newItem) {
            is MarkdownVariable.StringVal -> if (newItem.value.trim().isEmpty()) return
            is MarkdownVariable.ObjectVal -> {
                val title = newItem.properties["title"]?.asString()?.trim()
                if (title != null && title.isEmpty()) return
                val name = newItem.properties["name"]?.asString()?.trim()
                if (name != null && name.isEmpty()) return
            }
            else -> {}
        }

        val existing = state[into]
        val arr = when (existing) {
            is MarkdownVariable.ArrayVal -> existing.items.toMutableList().apply { add(newItem) }
            null -> listOf(newItem)
            else -> listOf(existing, newItem)
        }
        state[into] = MarkdownVariable.ArrayVal(arr)
    }

    fun removeItem(
        from: String,
        match: String,
        state: MutableMap<String, MarkdownVariable>
    ) {
        val trimmedMatch = match.trim().trim('"', '\'')
        if (trimmedMatch.isEmpty()) return

        val stateKey = trimmedMatch.removePrefix("$")
        val matchTarget = state[stateKey]?.asString() ?: trimmedMatch

        val existing = state[from] as? MarkdownVariable.ArrayVal ?: return
        val items = existing.items.toMutableList()

        val intIdx = matchTarget.toIntOrNull()
        if (intIdx != null && intIdx in items.indices) {
            items.removeAt(intIdx)
            state[from] = MarkdownVariable.ArrayVal(items)
            return
        }

        val foundIdx = items.indexOfFirst { item ->
            if (item is MarkdownVariable.ObjectVal) {
                val id = item.properties["id"]?.asString()
                if (id == matchTarget || id == trimmedMatch) return@indexOfFirst true
                val taskId = item.properties["taskId"]?.asString()
                if (taskId == matchTarget || taskId == trimmedMatch) return@indexOfFirst true
                val key = item.properties["key"]?.asString()
                if (key == matchTarget || key == trimmedMatch) return@indexOfFirst true
                item.properties.values.any { it.asString() == matchTarget || it.asString() == trimmedMatch }
            } else {
                item.asString() == matchTarget || item.asString() == trimmedMatch
            }
        }

        if (foundIdx != -1) {
            items.removeAt(foundIdx)
            state[from] = MarkdownVariable.ArrayVal(items)
        }
    }

    fun updatePath(
        key: String,
        value: String?,
        toggle: Boolean,
        state: MutableMap<String, MarkdownVariable>
    ): Boolean {
        val trimmedKey = key.trim()
        val bracketOpen = trimmedKey.indexOf('[')
        val bracketClose = trimmedKey.indexOf(']')
        if (bracketOpen == -1 || bracketClose <= bracketOpen) return false

        val arrayKey = trimmedKey.substring(0, bracketOpen).trim()
        val selector = trimmedKey.substring(bracketOpen + 1, bracketClose).trim()
        val rawSubpath = if (bracketClose + 1 < trimmedKey.length) {
            trimmedKey.substring(bracketClose + 1).trim('.', ' ')
        } else ""

        val existingArr = state[arrayKey] as? MarkdownVariable.ArrayVal ?: return false
        val items = existingArr.items.toMutableList()

        val selectorKey = selector.removePrefix("$")
        val resolvedSelector = state[selectorKey]?.asString() ?: selector

        var targetIndex: Int? = resolvedSelector.toIntOrNull()?.takeIf { it in items.indices }
        if (targetIndex == null) {
            val idx = items.indexOfFirst { item ->
                if (item is MarkdownVariable.ObjectVal) {
                    val id = item.properties["id"]?.asString()
                    if (id == resolvedSelector || id == selector) return@indexOfFirst true
                    val taskId = item.properties["taskId"]?.asString()
                    if (taskId == resolvedSelector || taskId == selector) return@indexOfFirst true
                    val k = item.properties["key"]?.asString()
                    if (k == resolvedSelector || k == selector) return@indexOfFirst true
                    item.properties.values.any { it.asString() == resolvedSelector || it.asString() == selector }
                } else {
                    item.asString() == resolvedSelector || item.asString() == selector
                }
            }
            if (idx != -1) targetIndex = idx
        }

        val idx = targetIndex ?: return false
        val currentItem = items[idx]

        if (toggle) {
            if (rawSubpath.isEmpty()) {
                val next = when (currentItem) {
                    is MarkdownVariable.BoolVal -> MarkdownVariable.BoolVal(!currentItem.value)
                    else -> MarkdownVariable.BoolVal(true)
                }
                items[idx] = next
            } else if (currentItem is MarkdownVariable.ObjectVal) {
                val props = currentItem.properties.toMutableMap()
                val curVal = props[rawSubpath]
                val next = when (curVal) {
                    is MarkdownVariable.BoolVal -> MarkdownVariable.BoolVal(!curVal.value)
                    else -> MarkdownVariable.BoolVal(true)
                }
                props[rawSubpath] = next
                items[idx] = MarkdownVariable.ObjectVal(props)
            }
        } else if (value != null) {
            val newVal = when {
                value.equals("true", ignoreCase = true) -> MarkdownVariable.BoolVal(true)
                value.equals("false", ignoreCase = true) -> MarkdownVariable.BoolVal(false)
                value.toDoubleOrNull() != null -> MarkdownVariable.NumberVal(value.toDouble())
                state.containsKey(value.removePrefix("$")) -> state[value.removePrefix("$")]!!
                else -> MarkdownArithmeticEvaluator.evaluateVariable(value, state)
                    ?: MarkdownVariable.StringVal(value.trim('"', '\''))
            }
            if (rawSubpath.isEmpty()) {
                items[idx] = newVal
            } else if (currentItem is MarkdownVariable.ObjectVal) {
                val props = currentItem.properties.toMutableMap()
                props[rawSubpath] = newVal
                items[idx] = MarkdownVariable.ObjectVal(props)
            }
        }

        state[arrayKey] = MarkdownVariable.ArrayVal(items)
        return true
    }

    fun resolvePath(key: String, state: Map<String, MarkdownVariable>): MarkdownVariable? {
        val trimmedKey = key.trim()
        val bracketOpen = trimmedKey.indexOf('[')
        val bracketClose = trimmedKey.indexOf(']')
        if (bracketOpen == -1 || bracketClose <= bracketOpen) return null

        val arrayKey = trimmedKey.substring(0, bracketOpen).trim()
        val selector = trimmedKey.substring(bracketOpen + 1, bracketClose).trim()
        val rawSubpath = if (bracketClose + 1 < trimmedKey.length) {
            trimmedKey.substring(bracketClose + 1).trim('.', ' ')
        } else ""

        val arr = (state[arrayKey] as? MarkdownVariable.ArrayVal)?.items ?: return null
        val selectorKey = selector.removePrefix("$")
        val resolvedSelector = state[selectorKey]?.asString() ?: selector

        var targetItem: MarkdownVariable? = resolvedSelector.toIntOrNull()?.let { if (it in arr.indices) arr[it] else null }
        if (targetItem == null) {
            targetItem = arr.firstOrNull { item ->
                if (item is MarkdownVariable.ObjectVal) {
                    val id = item.properties["id"]?.asString()
                    if (id == resolvedSelector || id == selector) return@firstOrNull true
                    val taskId = item.properties["taskId"]?.asString()
                    if (taskId == resolvedSelector || taskId == selector) return@firstOrNull true
                    val k = item.properties["key"]?.asString()
                    if (k == resolvedSelector || k == selector) return@firstOrNull true
                    item.properties.values.any { it.asString() == resolvedSelector || it.asString() == selector }
                } else {
                    item.asString() == resolvedSelector || item.asString() == selector
                }
            }
        }

        val item = targetItem ?: return null
        if (rawSubpath.isEmpty()) return item
        return (item as? MarkdownVariable.ObjectVal)?.properties?.get(rawSubpath)
    }

    private fun splitTopLevel(input: String, separator: Char): List<String> {
        val results = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0
        var inQuotes = false
        var quoteChar = '"'

        for (ch in input) {
            if ((ch == '"' || ch == '\'') && (!inQuotes || ch == quoteChar)) {
                inQuotes = !inQuotes
                quoteChar = ch
                current.append(ch)
            } else if (!inQuotes) {
                if (ch == '{' || ch == '[' || ch == '(') depth++
                else if (ch == '}' || ch == ']' || ch == ')') depth--

                if (ch == separator && depth == 0) {
                    results.add(current.toString().trim())
                    current.clear()
                    continue
                }
                current.append(ch)
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) results.add(current.toString().trim())
        return results
    }

    private fun firstUnquotedColon(input: String): Int {
        var inQuotes = false
        var quoteChar = '"'
        var depth = 0
        for ((idx, ch) in input.withIndex()) {
            if ((ch == '"' || ch == '\'') && (!inQuotes || ch == quoteChar)) {
                inQuotes = !inQuotes
                quoteChar = ch
            } else if (!inQuotes) {
                if (ch == '{' || ch == '[' || ch == '(') depth++
                else if (ch == '}' || ch == ']' || ch == ')') depth--
                else if (ch == ':' && depth == 0) return idx
            }
        }
        return -1
    }
}
