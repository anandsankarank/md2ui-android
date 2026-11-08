package com.amdui.parser.handlers

import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Handles pre-parsed structured data declarations (`@dataset([ ... ])`). Priority: 3.
 */
class DataVariableHandler : MarkdownLineHandler, com.amdui.parser.MarkdownResettableHandler, com.amdui.parser.MarkdownFinalizableHandler {
    override val priority: Int = 4

    private var inMultiLine = false
    private var variableKey = ""
    private val buffer = StringBuilder()
    private var parenDepth = 0
    private var inQuotes = false
    private var quoteChar = ' '
    private var escaped = false

    override fun reset() {
        inMultiLine = false
        variableKey = ""
        buffer.clear()
        parenDepth = 0
        inQuotes = false
        quoteChar = ' '
        escaped = false
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inMultiLine && variableKey.isNotEmpty()) {
            commitPayload(variableKey, buffer.toString(), context)
            reset()
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inMultiLine || (trimmed.startsWith("@") && trimmed.contains('('))
    }

    private fun scanParens(text: String): Int {
        for (i in text.indices) {
            val ch = text[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inQuotes) {
                escaped = true
                continue
            }
            if (inQuotes) {
                if (ch == quoteChar) {
                    inQuotes = false
                }
                continue
            }
            if (ch == '"' || ch == '\'') {
                inQuotes = true
                quoteChar = ch
                continue
            }
            if (ch == '(') {
                parenDepth++
            } else if (ch == ')') {
                parenDepth--
                if (parenDepth == 0) {
                    return i
                }
            }
        }
        return -1
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (!inMultiLine) {
            val parenStart = trimmed.indexOf('(')
            variableKey = trimmed.substring(1, parenStart).trim()
            val afterParen = trimmed.substring(parenStart + 1)

            parenDepth = 1
            inQuotes = false
            quoteChar = ' '
            escaped = false

            val closeIdx = scanParens(afterParen)
            if (closeIdx != -1) {
                // Single line: @key(value)
                val jsonPayload = afterParen.substring(0, closeIdx).trim()
                commitPayload(variableKey, jsonPayload, context)
                reset()
                return
            } else {
                inMultiLine = true
                buffer.clear()
                buffer.append(afterParen).append("\n")
                return
            }
        }

        if (inMultiLine) {
            val closeIdx = scanParens(line)
            if (closeIdx != -1) {
                inMultiLine = false
                val remaining = line.substring(0, closeIdx)
                buffer.append(remaining)
                commitPayload(variableKey, buffer.toString(), context)
                reset()
            } else {
                buffer.append(line).append("\n")
            }
        }
    }

    private fun commitPayload(key: String, payload: String, context: MarkdownParserContext) {
        val trimmedPayload = payload.trim()
        val isArrayOrObjectLiteral = (trimmedPayload.startsWith("[") && trimmedPayload.endsWith("]")) ||
                (trimmedPayload.startsWith("{") && trimmedPayload.endsWith("}"))
        val isExternallyProvided = isArrayOrObjectLiteral && (context.parsedRecords[key] != null || context.variables[key] != null)

        val variable = resolvePayload(trimmedPayload, context)
        if (!isExternallyProvided) {
            context.setVariable(key, variable)
            storeRecords(key, variable, context)
        } else {
            val existing = context.variables[key]
            if (existing != null) {
                storeRecords(key, existing, context)
            }
        }
    }

    private fun resolvePayload(raw: String, context: MarkdownParserContext): MarkdownVariable {
        val trimmed = raw.trim()
        val countMatch = Regex("""^([\w$@.]+)\.(count|length|completedCount|pendingCount)$""", RegexOption.IGNORE_CASE).matchEntire(trimmed)
        if (countMatch != null) {
            val targetKey = countMatch.groupValues[1].removePrefix("@").removePrefix("root.")
            val metric = countMatch.groupValues[2].lowercase()
            val computed = (context.variables[targetKey] as? MarkdownVariable.ArrayVal)?.let { arr ->
                when (metric) {
                    "count", "length" -> MarkdownVariable.NumberVal(arr.items.size.toDouble())
                    "completedcount" -> {
                        val c = arr.items.count { item ->
                            if (item is MarkdownVariable.ObjectVal) {
                                val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                                return@count v?.asBoolean() == true
                            }
                            false
                        }
                        MarkdownVariable.NumberVal(c.toDouble())
                    }
                    "pendingcount" -> {
                        val c = arr.items.count { item ->
                            if (item is MarkdownVariable.ObjectVal) {
                                val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                                return@count v?.asBoolean() == false
                            }
                            false
                        }
                        MarkdownVariable.NumberVal(c.toDouble())
                    }
                    else -> null
                }
            } ?: context.parsedRecords[targetKey]?.let { records ->
                when (metric) {
                    "count", "length" -> MarkdownVariable.NumberVal(records.size.toDouble())
                    "completedcount" -> {
                        val c = records.count { r ->
                            val v = r["isCompleted"] ?: r["completed"] ?: r["done"] ?: r["isDone"]
                            v?.asBoolean() == true
                        }
                        MarkdownVariable.NumberVal(c.toDouble())
                    }
                    "pendingcount" -> {
                        val c = records.count { r ->
                            val v = r["isCompleted"] ?: r["completed"] ?: r["done"] ?: r["isDone"]
                            v?.asBoolean() == false
                        }
                        MarkdownVariable.NumberVal(c.toDouble())
                    }
                    else -> null
                }
            }
            if (computed != null) {
                return computed
            }
        }

        if ((trimmed.startsWith("[") && trimmed.endsWith("]")) || (trimmed.startsWith("{") && trimmed.endsWith("}"))) {
            return parseJsonOrPrimitive(trimmed)
        }

        if ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) || (trimmed.startsWith("'") && trimmed.endsWith("'"))) {
            return MarkdownVariable.StringVal(trimmed.substring(1, trimmed.length - 1))
        }

        if (trimmed.equals("true", ignoreCase = true)) return MarkdownVariable.BoolVal(true)
        if (trimmed.equals("false", ignoreCase = true)) return MarkdownVariable.BoolVal(false)
        val num = trimmed.toDoubleOrNull()
        if (num != null) return MarkdownVariable.NumberVal(num)

        if (com.amdui.parser.MarkdownArithmeticEvaluator.hasArithmeticOperators(trimmed)) {
            return MarkdownVariable.StringVal(trimmed)
        }

        return parseJsonOrPrimitive(trimmed)
    }

    private fun storeRecords(key: String, variable: MarkdownVariable, context: MarkdownParserContext) {
        when (variable) {
            is MarkdownVariable.ArrayVal -> {
                context.parsedRecords[key] = variable.asLoopRecords()
            }
            is MarkdownVariable.ObjectVal -> {
                context.parsedRecords[key] = listOf(variable.flatten())
            }
            else -> {}
        }
    }

    private fun parseJsonOrPrimitive(raw: String): MarkdownVariable {
        val trimmed = raw.trim()
        if (trimmed.equals("true", ignoreCase = true)) return MarkdownVariable.BoolVal(true)
        if (trimmed.equals("false", ignoreCase = true)) return MarkdownVariable.BoolVal(false)
        val num = trimmed.toDoubleOrNull()
        if (num != null) return MarkdownVariable.NumberVal(num)

        try {
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                val array = JSONArray(trimmed)
                val list = mutableListOf<MarkdownVariable>()
                for (i in 0 until array.length()) {
                    list.add(fromJsonObject(array.get(i)))
                }
                return MarkdownVariable.ArrayVal(list)
            }
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                val obj = JSONObject(trimmed)
                val map = mutableMapOf<String, MarkdownVariable>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    map[k] = fromJsonObject(obj.get(k))
                }
                return MarkdownVariable.ObjectVal(map)
            }
        } catch (_: Exception) {}

        // Relaxed comma-separated array: [filterJohn, filterJane, filterAlex, filterSam]
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            val inner = trimmed.substring(1, trimmed.length - 1).trim()
            if (inner.isEmpty()) return MarkdownVariable.ArrayVal(emptyList())
            val items = inner.split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
            return MarkdownVariable.ArrayVal(items.map { parseJsonOrPrimitive(it) })
        }

        return MarkdownVariable.parseDateOrString(trimmed)
    }

    private fun fromJsonObject(any: Any): MarkdownVariable = when (any) {
        is JSONObject -> {
            val map = mutableMapOf<String, MarkdownVariable>()
            val keys = any.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = fromJsonObject(any.get(k))
            }
            MarkdownVariable.ObjectVal(map)
        }
        is JSONArray -> {
            val list = mutableListOf<MarkdownVariable>()
            for (i in 0 until any.length()) {
                list.add(fromJsonObject(any.get(i)))
            }
            MarkdownVariable.ArrayVal(list)
        }
        is Number -> MarkdownVariable.NumberVal(any.toDouble())
        is Boolean -> MarkdownVariable.BoolVal(any)
        else -> {
            val str = any.toString()
            if (str.equals("true", ignoreCase = true)) MarkdownVariable.BoolVal(true)
            else if (str.equals("false", ignoreCase = true)) MarkdownVariable.BoolVal(false)
            else {
                val num = str.toDoubleOrNull()
                if (num != null) MarkdownVariable.NumberVal(num)
                else MarkdownVariable.parseDateOrString(str)
            }
        }
    }
}
