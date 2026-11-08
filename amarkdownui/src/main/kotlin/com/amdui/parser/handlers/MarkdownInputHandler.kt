package com.amdui.parser.handlers

import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownTag
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler
import kotlin.math.abs

/**
 * Handles interactive form inputs (`??? id: text ... ???` and single-line shorthand `??? widget "Label" group:name`). Priority: 5.
 */
class MarkdownInputHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 8

    private var inInputBlock = false
    private var inputId = ""
    private var inputType = MarkdownInput.InputType.Text
    private var label: String? = null
    private var placeholder: String? = null
    private var defaultValue: MarkdownVariable? = null
    private var isSecure = false
    private var isRequired = false
    private var requiredMessage: String? = null
    private var ruleExpression: String? = null
    private val pendingRuleStrings = mutableListOf<String>()
    private var helperNotes: String? = null
    private var notesPanelId: String? = null
    private var options = mutableListOf<MarkdownInput.Option>()
    private var min: Double? = null
    private var max: Double? = null
    private var step: Double? = null
    private val attributes = mutableMapOf<String, String>()
    private var inBody = false
    private val bodyLines = mutableListOf<String>()

    override fun reset() {
        inInputBlock = false
        inputId = ""
        inputType = MarkdownInput.InputType.Text
        label = null
        placeholder = null
        defaultValue = null
        isSecure = false
        isRequired = false
        requiredMessage = null
        ruleExpression = null
        pendingRuleStrings.clear()
        helperNotes = null
        notesPanelId = null
        options.clear()
        min = null
        max = null
        step = null
        attributes.clear()
        inBody = false
        bodyLines.clear()
    }

    override fun finalize(context: MarkdownParserContext) {
        if (inInputBlock) {
            inInputBlock = false
            emitInput(context)
        }
        reset()
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return inInputBlock || trimmed.startsWith("???")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        // Multi-line closing
        if (inInputBlock && trimmed == "???") {
            inInputBlock = false
            emitInput(context)
            return
        }

        // Single-line bounded: ??? id "Label" ???
        if (!inInputBlock && trimmed.startsWith("???") && trimmed.endsWith("???") && trimmed.length > 6) {
            val spec = trimmed.substring(3, trimmed.length - 3).trim()
            reset()
            parseSingleLine(spec)
            emitInput(context)
            return
        }

        // Multi-line block opening or single-line declaration
        if (!inInputBlock && trimmed.startsWith("???") && trimmed.length > 3) {
            val spec = trimmed.substring(3).trim()
            reset()

            // Check if it's single line shorthand: ??? widget "Label" group:...
            if (isSingleLineDeclaration(spec)) {
                parseSingleLine(spec)
                emitInput(context)
                return
            }

            inInputBlock = true
            parseHeader(spec)
            return
        }

        // Inside multi-line input block
        if (inInputBlock) {
            if (trimmed == "---") {
                inBody = true
                return
            }
            if (inBody) {
                bodyLines.add(line)
            } else {
                parseBodyLine(trimmed)
            }
        }
    }

    private fun tokenize(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var quoteChar = '"'
        var bracketDepth = 0

        for (ch in input) {
            if ((ch == '"' || ch == '\'') && (!inQuotes || ch == quoteChar)) {
                inQuotes = !inQuotes
                quoteChar = ch
                current.append(ch)
            } else if (ch == '[' && !inQuotes) {
                bracketDepth++
                current.append(ch)
            } else if (ch == ']' && !inQuotes) {
                if (bracketDepth > 0) bracketDepth--
                current.append(ch)
            } else if (ch.isWhitespace() && !inQuotes && bracketDepth == 0) {
                if (current.isNotEmpty()) {
                    tokens.add(current.toString())
                    current.clear()
                }
            } else {
                current.append(ch)
            }
        }
        if (current.isNotEmpty()) tokens.add(current.toString())
        return tokens
    }

    private fun isSingleLineDeclaration(spec: String): Boolean {
        val tokens = tokenize(spec)
        // If it's a single token, it's a standard multi-line opener (e.g. `??? username`)
        if (tokens.size <= 1) return false

        // If it's "id: typeOf" with only a single type word following ':', it's a multi-line header
        if (tokens.size == 2 && tokens[0].endsWith(":") && !tokens[1].contains(":") && !tokens[1].contains("=") && !tokens[1].startsWith("\"") && !tokens[1].startsWith("'")) {
            return false
        }

        // Single line declaration has a quoted label or key: value / key=value attributes
        if (spec.contains('"') || spec.contains('\'') || spec.contains('=')) {
            return true
        }
        // Any token after the first containing ':' (e.g. `value: 65`, `group:name`, `min: 0`), or first token having `key:val`
        if (tokens.drop(1).any { it.contains(':') }) {
            return true
        }
        if (tokens[0].contains(':') && !tokens[0].endsWith(':')) {
            return true
        }
        return false
    }

    private fun parseHeader(spec: String) {
        val parts = spec.split(':')
        if (parts.size >= 2) {
            inputId = parts[0].trim()
            inputType = MarkdownInput.InputType.fromString(parts[1].trim())
        } else {
            val spaceParts = spec.split(Regex("""\s+"""))
            inputId = spaceParts.firstOrNull() ?: "input"
            if (spaceParts.size > 1) {
                inputType = MarkdownInput.InputType.fromString(spaceParts[1])
            }
        }
    }

    private fun parseSingleLine(spec: String) {
        val tokens = tokenize(spec)
        val knownWidgets = setOf(
            "text", "textarea", "slider", "toggle", "datepicker", "selections",
            "singleselection", "segmented", "radio", "checkbox", "progress",
            "searchablepicker", "picker", "select"
        )
        val knownValueTypes = setOf(
            "string", "email", "phone", "number", "decimal", "date", "boolean"
        )
        val knownAttributeKeys = setOf(
            "id", "typeof", "input", "type", "label", "placeholder", "secure",
            "required", "rule", "group", "default", "value", "total", "min",
            "max", "step", "options", "style", "disabled", "enabled", "notes"
        )

        var explicitType: String? = null
        var explicitValueType: String? = null

        fun applyKeyValue(k: String, cleanVal: String) {
            when (k) {
                "id" -> inputId = cleanVal
                "typeof", "input" -> explicitType = cleanVal
                "type" -> explicitValueType = cleanVal
                "label" -> label = cleanVal
                "placeholder" -> placeholder = cleanVal
                "secure" -> isSecure = cleanVal.equals("true", ignoreCase = true)
                "required" -> {
                    isRequired = !cleanVal.equals("false", ignoreCase = true)
                    if (cleanVal.isNotEmpty() && !cleanVal.equals("true", ignoreCase = true) && !cleanVal.equals("false", ignoreCase = true)) {
                        requiredMessage = cleanVal
                    }
                }
                "rule" -> {
                    ruleExpression = cleanVal
                    pendingRuleStrings.add(cleanVal)
                }
                "group" -> attributes["group"] = cleanVal
                "default", "value" -> {
                    defaultValue = MarkdownVariable.from(cleanVal)
                    attributes[k] = cleanVal
                }
                "total" -> {
                    max = cleanVal.toDoubleOrNull()
                    attributes["total"] = cleanVal
                }
                "min" -> min = cleanVal.toDoubleOrNull()
                "max" -> max = cleanVal.toDoubleOrNull()
                "step" -> step = cleanVal.toDoubleOrNull()
                "notes" -> {
                    if (cleanVal.startsWith(">>>")) notesPanelId = cleanVal.substring(3).trim() else helperNotes = cleanVal
                }
                "options" -> {
                    val optsStr = cleanVal.trim('[', ']')
                    options = optsStr.split(',').map { it.trim().trim('"', '\'') }
                        .map { MarkdownInput.Option(it, it) }.toMutableList()
                }
                else -> attributes[k] = cleanVal
            }
        }

        var i = 0
        while (i < tokens.size) {
            val token = tokens[i]
            val lower = token.lowercase()
            if (token.endsWith(':') && token.length > 1) {
                val candidateKey = token.dropLast(1).trim()
                val lowerKey = candidateKey.lowercase()
                if (i == 0 && inputId.isEmpty() && !knownWidgets.contains(lowerKey) && !knownValueTypes.contains(lowerKey) && !knownAttributeKeys.contains(lowerKey)) {
                    inputId = candidateKey
                    i++
                    continue
                }
                if (i + 1 < tokens.size) {
                    val nextVal = cleanQuotedString(tokens[i + 1])
                    applyKeyValue(lowerKey, nextVal)
                    i += 2
                    continue
                }
            }
            if (token.contains(':')) {
                val colonIdx = token.indexOf(':')
                val prefix = token.substring(0, colonIdx)
                val suffix = token.substring(colonIdx + 1)
                val cleanVal = cleanQuotedString(suffix)
                applyKeyValue(prefix.lowercase(), cleanVal)
            } else if (token.contains('=')) {
                val k = token.substringBefore('=').lowercase()
                val cleanVal = cleanQuotedString(token.substringAfter('='))
                applyKeyValue(k, cleanVal)
            } else if ((token.startsWith("\"") && token.endsWith("\"")) || (token.startsWith("'") && token.endsWith("'"))) {
                label = token.substring(1, token.length - 1)
            } else if (lower == "required") {
                isRequired = true
            } else if (lower == "disabled") {
                attributes["disabled"] = "true"
            } else if (lower == "secure" || lower == "password") {
                isSecure = true
                if (explicitType == null) explicitType = "text"
            } else if (knownWidgets.contains(lower)) {
                if (explicitType == null) explicitType = lower
            } else if (knownValueTypes.contains(lower)) {
                if (explicitValueType == null) explicitValueType = lower
            } else if (inputId.isEmpty()) {
                inputId = token
            }
            i++
        }

        if (inputId.isEmpty()) {
            if (!label.isNullOrEmpty()) {
                inputId = label!!.lowercase().replace(" ", "_")
            } else if (explicitType != null) {
                inputId = explicitType!!
            } else {
                inputId = "input_${abs(spec.hashCode())}"
            }
        }

        val finalTypeStr = explicitType ?: explicitValueType ?: if (knownWidgets.contains(inputId.lowercase())) inputId.lowercase() else "text"
        inputType = MarkdownInput.InputType.fromString(finalTypeStr)
    }

    private fun parseBodyLine(line: String) {
        val trimmed = line.trim()
        val lower = trimmed.lowercase()
        if (lower.startsWith("- ") || lower.startsWith("* ")) {
            val item = trimmed.substring(2).trim()
            if (item.contains(':')) {
                val optId = item.substringBefore(':').trim()
                val optLabel = item.substringAfter(':').trim()
                options.add(MarkdownInput.Option(optId, optLabel))
            } else {
                options.add(MarkdownInput.Option(item, item))
            }
            return
        }
        when {
            lower.startsWith("typeof:") -> inputType = MarkdownInput.InputType.fromString(trimmed.substringAfter(':').trim())
            lower.startsWith("input:") -> inputType = MarkdownInput.InputType.fromString(trimmed.substringAfter(':').trim())
            lower.startsWith("type:") -> {
                val v = trimmed.substringAfter(':').trim().trim('"', '\'')
                attributes["type"] = v
                val inferred = MarkdownInput.InputType.fromString(v)
                if (inferred != MarkdownInput.InputType.Text || v.lowercase() == "text") {
                    inputType = inferred
                }
            }
            lower.startsWith("label:") -> label = trimmed.substringAfter(':').trim().trim('"', '\'')
            lower.startsWith("placeholder:") -> placeholder = trimmed.substringAfter(':').trim().trim('"', '\'')
            lower.startsWith("style:") -> {
                val v = trimmed.substringAfter(':').trim().trim('"', '\'')
                attributes["style"] = v
            }
            lower.startsWith("secure:") -> isSecure = trimmed.substringAfter(':').trim().toBoolean()
            lower.startsWith("required:") -> {
                isRequired = true
                val msg = trimmed.substringAfter(':').trim()
                if (msg.isNotEmpty() && !msg.equals("true", ignoreCase = true)) {
                    requiredMessage = msg.trim('"', '\'')
                }
            }
            lower == "required" -> isRequired = true
            lower == "secure" || lower == "password" -> isSecure = true
            lower.startsWith("rule:") -> {
                val r = trimmed.substringAfter(':').trim()
                ruleExpression = r
                pendingRuleStrings.add(r)
            }
            lower.startsWith("notes:") -> {
                val n = trimmed.substringAfter(':').trim()
                if (n.startsWith(">>>")) notesPanelId = n.substring(3).trim() else helperNotes = n
            }
            lower.startsWith("options:") -> {
                val optsStr = trimmed.substringAfter(':').trim().trim('[', ']')
                options = optsStr.split(',').map { it.trim().trim('"', '\'') }.map { MarkdownInput.Option(it, it) }.toMutableList()
            }
            lower.startsWith("min:") -> min = trimmed.substringAfter(':').trim().toDoubleOrNull()
            lower.startsWith("max:") -> max = trimmed.substringAfter(':').trim().toDoubleOrNull()
            lower.startsWith("total:") -> {
                val v = trimmed.substringAfter(':').trim().trim('"', '\'')
                max = v.toDoubleOrNull()
                attributes["total"] = v
            }
            lower.startsWith("step:") -> step = trimmed.substringAfter(':').trim().toDoubleOrNull()
            lower.startsWith("default:") || lower.startsWith("value:") -> {
                val k = trimmed.substringBefore(':').trim().lowercase()
                val v = trimmed.substringAfter(':').trim().trim('"', '\'')
                defaultValue = MarkdownVariable.from(v)
                attributes[k] = v
            }
            lower == "disabled" -> attributes["disabled"] = "true"
            trimmed.contains(':') -> {
                val k = trimmed.substringBefore(':').trim()
                val v = trimmed.substringAfter(':').trim().trim('"', '\'')
                attributes[k] = v
            }
            else -> {
                val inferred = MarkdownInput.InputType.fromString(lower)
                if (inferred != MarkdownInput.InputType.Text) {
                    inputType = inferred
                }
            }
        }
    }

    private fun parseRule(raw: String, contextField: String): com.amdui.entity.MarkdownInputValidationRule? {
        val trimmed = cleanQuotedString(raw)
        val parts = trimmed.split("->")
        if (parts.size >= 2) {
            val exprStr = parts[0].trim()
            val msgRaw = parts.subList(1, parts.size).joinToString("->").trim()
            val msg = cleanQuotedString(msgRaw)
            val expr = com.amdui.parser.MarkdownRuleExprParser.parse(exprStr, contextField)
            return com.amdui.entity.MarkdownInputValidationRule(failsIf = expr, errorMessage = msg)
        } else {
            val expr = com.amdui.parser.MarkdownRuleExprParser.parse(trimmed, contextField)
            return com.amdui.entity.MarkdownInputValidationRule(failsIf = expr, errorMessage = "Invalid input")
        }
    }

    private fun cleanQuotedString(s: String): String {
        var t = s.trim()
        if (((t.startsWith("\"") && t.endsWith("\"")) || (t.startsWith("'") && t.endsWith("'"))) && t.length >= 2) {
            t = t.substring(1, t.length - 1)
        } else {
            if (t.startsWith("\"") || t.startsWith("'")) t = t.substring(1)
            if (t.endsWith("\"") || t.endsWith("'")) t = t.substring(0, t.length - 1)
        }
        return t.trim()
    }

    private fun emitInput(context: MarkdownParserContext) {
        val effectiveLabel = label ?: if (bodyLines.isNotEmpty()) {
            if (bodyLines.size == 1) {
                bodyLines[0].trim().removeSurrounding("**").trim()
            } else {
                bodyLines.joinToString("\n").trim()
            }
        } else null

        val effectiveNotes = helperNotes ?: if (label != null && bodyLines.isNotEmpty()) {
            bodyLines.joinToString("\n").trim()
        } else null

        val resolvedId = inputId.ifEmpty { "input_${context.currentLineNumber}" }
        val targetField = attributes["group"] ?: resolvedId

        val allRules = mutableListOf<com.amdui.entity.MarkdownInputValidationRule>()
        if (isRequired) {
            val defaultMsg = requiredMessage ?: "${label ?: targetField} is required"
            allRules.add(
                com.amdui.entity.MarkdownInputValidationRule(
                    failsIf = com.amdui.entity.MarkdownRuleExpr.Not(com.amdui.entity.MarkdownRuleExpr.Truthy(targetField)),
                    errorMessage = defaultMsg
                )
            )
        }
        for (ruleStr in pendingRuleStrings) {
            val parsed = parseRule(ruleStr, targetField)
            if (parsed != null) {
                allRules.add(parsed)
            }
        }

        val effectiveMin = min ?: attributes["min"]?.toDoubleOrNull()
        val effectiveMax = max ?: attributes["max"]?.toDoubleOrNull()
        val effectiveStep = step ?: attributes["step"]?.toDoubleOrNull()

        val input = MarkdownInput(
            id = resolvedId,
            type = inputType,
            label = effectiveLabel,
            placeholder = placeholder,
            defaultValue = defaultValue,
            isSecure = isSecure,
            isRequired = isRequired,
            requiredMessage = requiredMessage,
            ruleExpression = ruleExpression,
            validationRules = allRules,
            options = options.toList(),
            min = effectiveMin,
            max = effectiveMax,
            step = effectiveStep,
            helperNotes = effectiveNotes,
            notesPanelId = notesPanelId,
            style = attributes["style"],
            attributes = attributes.toMap()
        )
        val tag = MarkdownTag.Input(input)
        context.startElement(tag)
        context.endElement(tag)
    }
}

