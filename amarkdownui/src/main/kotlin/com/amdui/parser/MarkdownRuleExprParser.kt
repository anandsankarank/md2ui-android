package com.amdui.parser

import com.amdui.entity.MarkdownRuleExpr

/**
 * Parses rule expressions and conditional expressions into [MarkdownRuleExpr].
 */
object MarkdownRuleExprParser {

    private val parseCache = java.util.concurrent.ConcurrentHashMap<String, MarkdownRuleExpr>()
    private val LEN_COMPARE_REGEX = Regex("""^length(?:\(@?([\w$.]+)\))?\s*(<=|>=|==|!=|<|>)\s*length(?:\(@?([\w$.]+)\))?$""", RegexOption.IGNORE_CASE)
    private val LEN_NUM_REGEX = Regex("""^length(?:\(@?([\w$.]+)\))?\s*(<=|>=|==|!=|<|>)\s*(\d+)$""", RegexOption.IGNORE_CASE)
    private val EQ_FIELD_SPLIT_REGEX = Regex("""==\s*@""")
    private val NEQ_FIELD_SPLIT_REGEX = Regex("""!=\s*@""")
    private val COUNT_REGEX = Regex("""^@?([\w$.]+)#\s*(>=|<=|==|!=|>|<)\s*(\d+)$""")
    private val NOT_IN_SET_REGEX = Regex("""^@?([\w$.]+)\s*(?:not\s+in|!=)\s*\[(.*)\]$""", RegexOption.IGNORE_CASE)
    private val IN_SET_REGEX = Regex("""^@?([\w$.]+)\s*(?:in|==|=)\s*\[(.*)\]$""", RegexOption.IGNORE_CASE)
    private val MOD_REGEX = Regex("""^@?([\w$.]+)\s*%\s*(-?[\d.]+)\s*(!=|==|=)\s*(-?[\d.]+)$""")
    private val NUM_REGEX = Regex("""^@?([\w$.]+)\s*(>=|<=|>|<)\s*(-?[\d.]+|@?[\w$.]+)$""")
    private val EQ_REGEX = Regex("""^@?([\w$.]+)\s*(?:==|=)\s*(.+)$""")
    private val NEQ_REGEX = Regex("""^@?([\w$.]+)\s*!=\s*(.+)$""")

    fun parse(raw: String, contextField: String? = null): MarkdownRuleExpr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MarkdownRuleExpr.Truthy("")

        val cacheKey = "${contextField ?: ""}|$trimmed"
        parseCache[cacheKey]?.let { return it }

        val parsed = parseInternal(trimmed, contextField)
        if (parseCache.size >= 512) {
            parseCache.clear()
        }
        parseCache[cacheKey] = parsed
        return parsed
    }

    private fun parseInternal(trimmed: String, contextField: String? = null): MarkdownRuleExpr {

        if (trimmed.equals("true", ignoreCase = true)) return MarkdownRuleExpr.Literal(true)
        if (trimmed.equals("false", ignoreCase = true)) return MarkdownRuleExpr.Literal(false)

        // Check for logical OR (outside parentheses)
        val orParts = splitTopLevel(trimmed, "||")
        if (orParts.size > 1) {
            return orParts.map { parse(it, contextField) }
                .reduce { acc, expr -> MarkdownRuleExpr.Or(acc, expr) }
        }
        val orWordParts = splitTopLevel(trimmed, "or")
        if (orWordParts.size > 1) {
            return orWordParts.map { parse(it, contextField) }
                .reduce { acc, expr -> MarkdownRuleExpr.Or(acc, expr) }
        }

        // Check for logical AND (outside parentheses)
        val andParts = splitTopLevel(trimmed, "&&")
        if (andParts.size > 1) {
            return andParts.map { parse(it, contextField) }
                .reduce { acc, expr -> MarkdownRuleExpr.And(acc, expr) }
        }
        val andWordParts = splitTopLevel(trimmed, "and")
        if (andWordParts.size > 1) {
            return andWordParts.map { parse(it, contextField) }
                .reduce { acc, expr -> MarkdownRuleExpr.And(acc, expr) }
        }

        // Check for NOT
        if (trimmed.startsWith("not ", ignoreCase = true)) {
            return MarkdownRuleExpr.Not(parse(trimmed.substring(4).trim(), contextField))
        }
        if (trimmed.startsWith("!") && !trimmed.startsWith("!=")) {
            return MarkdownRuleExpr.Not(parse(trimmed.substring(1).trim(), contextField))
        }

        // Check for empty or empty(field)
        if (trimmed.equals("empty", ignoreCase = true) || trimmed.equals("empty()", ignoreCase = true)) {
            return MarkdownRuleExpr.Not(MarkdownRuleExpr.Truthy(contextField ?: "empty"))
        }
        if (trimmed.startsWith("empty(") && trimmed.endsWith(")")) {
            val inner = trimmed.substring(6, trimmed.length - 1).trim().removePrefix("@").removePrefix("$")
            val target = if (inner.isEmpty()) (contextField ?: "") else inner
            return MarkdownRuleExpr.Not(MarkdownRuleExpr.Truthy(target))
        }

        // Check for matches(pattern) or matches(field, pattern)
        if (trimmed.startsWith("matches(") && trimmed.endsWith(")")) {
            val inner = trimmed.substring(8, trimmed.length - 1).trim()
            val (target, pattern) = if (inner.contains(",") && !inner.startsWith("\"") && !inner.startsWith("'")) {
                val comma = inner.indexOf(',')
                val t = inner.substring(0, comma).trim().removePrefix("@").removePrefix("$")
                val p = inner.substring(comma + 1).trim().trim('"', '\'', '/')
                t to p
            } else {
                val t = contextField ?: ""
                val p = inner.trim('"', '\'', '/')
                t to p
            }
            return MarkdownRuleExpr.RegexMatch(target, pattern)
        }

        // Parentheses unwrap
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            return parse(trimmed.substring(1, trimmed.length - 1).trim(), contextField)
        }

        // Comparisons
        return parseComparison(trimmed, contextField)
    }

    private fun cleanField(raw: String): String = raw.trim().removePrefix("@").removePrefix("$")

    private fun parseComparison(expr: String, contextField: String? = null): MarkdownRuleExpr {
        // Cross-field length comparisons: length <= length(other)
        val lenCompMatch = LEN_COMPARE_REGEX.matchEntire(expr)
        if (lenCompMatch != null) {
            val lhs = cleanField(lenCompMatch.groupValues[1]).ifEmpty { contextField ?: "length" }
            val op = lenCompMatch.groupValues[2]
            val rhs = cleanField(lenCompMatch.groupValues[3]).ifEmpty { contextField ?: "length" }
            return MarkdownRuleExpr.LengthCompare(lhs, op, rhs)
        }

        // Numeric length comparisons: length < 3 or length(skills) < 2
        val lenNumMatch = LEN_NUM_REGEX.matchEntire(expr)
        if (lenNumMatch != null) {
            val lhs = cleanField(lenNumMatch.groupValues[1]).ifEmpty { contextField ?: "length" }
            val op = lenNumMatch.groupValues[2]
            val count = lenNumMatch.groupValues[3].toInt()
            return when (op) {
                "<" -> MarkdownRuleExpr.CountLT(lhs, count)
                "<=" -> MarkdownRuleExpr.CountLTE(lhs, count)
                ">" -> MarkdownRuleExpr.CountGT(lhs, count)
                ">=" -> MarkdownRuleExpr.CountGTE(lhs, count)
                "==" -> MarkdownRuleExpr.CountEQ(lhs, count)
                "!=" -> MarkdownRuleExpr.CountNEQ(lhs, count)
                else -> MarkdownRuleExpr.CountEQ(lhs, count)
            }
        }
        // Cross-field equality: field == @other
        if (expr.contains("== @") || expr.contains("==@")) {
            val parts = expr.split(EQ_FIELD_SPLIT_REGEX)
            return MarkdownRuleExpr.EqualsField(cleanField(parts[0]), cleanField(parts[1]))
        }
        if (expr.contains("!= @") || expr.contains("!=@")) {
            val parts = expr.split(NEQ_FIELD_SPLIT_REGEX)
            return MarkdownRuleExpr.NotEqualsField(cleanField(parts[0]), cleanField(parts[1]))
        }

        // Selection count: field# >= n, field# <= n, field# == n, field# != n, field# > n, field# < n
        val countMatch = COUNT_REGEX.matchEntire(expr)
        if (countMatch != null) {
            val field = cleanField(countMatch.groupValues[1])
            val op = countMatch.groupValues[2]
            val count = countMatch.groupValues[3].toInt()
            return when (op) {
                ">=" -> MarkdownRuleExpr.CountGTE(field, count)
                "<=" -> MarkdownRuleExpr.CountLTE(field, count)
                "==" -> MarkdownRuleExpr.CountEQ(field, count)
                "!=" -> MarkdownRuleExpr.CountNEQ(field, count)
                ">" -> MarkdownRuleExpr.CountGT(field, count)
                "<" -> MarkdownRuleExpr.CountLT(field, count)
                else -> MarkdownRuleExpr.CountEQ(field, count)
            }
        }

        // NotInSet: field not in [a, b, c] or field != [a, b, c]
        val notInSetMatch = NOT_IN_SET_REGEX.matchEntire(expr)
        if (notInSetMatch != null) {
            val field = cleanField(notInSetMatch.groupValues[1])
            val items = notInSetMatch.groupValues[2].split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
            return MarkdownRuleExpr.NotInSet(field, items)
        }

        // InSet: field in [a, b, c] or field = [a, b, c] or field == [a, b, c]
        val inSetMatch = IN_SET_REGEX.matchEntire(expr)
        if (inSetMatch != null) {
            val field = cleanField(inSetMatch.groupValues[1])
            val items = inSetMatch.groupValues[2].split(',').map { it.trim().trim('"', '\'') }.filter { it.isNotEmpty() }
            return MarkdownRuleExpr.InSet(field, items)
        }

        // Modulo: field % n != r or field % n == r or field % n = r
        val modMatch = MOD_REGEX.matchEntire(expr)
        if (modMatch != null) {
            val field = cleanField(modMatch.groupValues[1])
            val divisor = modMatch.groupValues[2].toDoubleOrNull() ?: 1.0
            val op = modMatch.groupValues[3]
            val remainder = modMatch.groupValues[4].toDoubleOrNull() ?: 0.0
            return if (op == "!=") {
                MarkdownRuleExpr.ModuloNotEquals(field, divisor, remainder)
            } else {
                MarkdownRuleExpr.ModuloEquals(field, divisor, remainder)
            }
        }

        // Regex not match: field ~!= pattern (must be checked BEFORE !=)
        if (expr.contains("~!=")) {
            val parts = expr.split("~!=", limit = 2)
            val lhs = cleanField(parts[0]).ifEmpty { contextField ?: "" }
            val pattern = parts[1].trim().trim('"', '\'', '/')
            return MarkdownRuleExpr.RegexNotMatch(lhs, pattern)
        }

        // Regex match: field ~= pattern
        if (expr.contains("~=")) {
            val parts = expr.split("~=", limit = 2)
            val lhs = cleanField(parts[0]).ifEmpty { contextField ?: "" }
            val pattern = parts[1].trim().trim('"', '\'', '/')
            return MarkdownRuleExpr.RegexMatch(lhs, pattern)
        }

        // Numeric >=, <=, >, < (with numeric literal or state variable identifier on RHS)
        val numMatch = NUM_REGEX.matchEntire(expr)
        if (numMatch != null) {
            val field = cleanField(numMatch.groupValues[1])
            val op = numMatch.groupValues[2]
            val rhsRaw = numMatch.groupValues[3].trim()
            val num = rhsRaw.toDoubleOrNull()
            if (num != null) {
                return when (op) {
                    ">=" -> MarkdownRuleExpr.NumericGTE(field, num)
                    "<=" -> MarkdownRuleExpr.NumericLTE(field, num)
                    ">" -> MarkdownRuleExpr.NumericGT(field, num)
                    "<" -> MarkdownRuleExpr.NumericLT(field, num)
                    else -> MarkdownRuleExpr.NumericGTE(field, num)
                }
            } else {
                val rhsField = cleanField(rhsRaw)
                return when (op) {
                    ">=" -> MarkdownRuleExpr.NumericGTE(field, 0.0, rhsField)
                    "<=" -> MarkdownRuleExpr.NumericLTE(field, 0.0, rhsField)
                    ">" -> MarkdownRuleExpr.NumericGT(field, 0.0, rhsField)
                    "<" -> MarkdownRuleExpr.NumericLT(field, 0.0, rhsField)
                    else -> MarkdownRuleExpr.NumericGTE(field, 0.0, rhsField)
                }
            }
        }

        // Equality: field == "val" or field = "val"
        val eqMatch = EQ_REGEX.matchEntire(expr)
        if (eqMatch != null) {
            val field = cleanField(eqMatch.groupValues[1])
            val value = eqMatch.groupValues[2].trim().trim('"', '\'')
            return MarkdownRuleExpr.Equals(field, value)
        }

        // Inequality: field != "val"
        val neqMatch = NEQ_REGEX.matchEntire(expr)
        if (neqMatch != null) {
            val field = cleanField(neqMatch.groupValues[1])
            val value = neqMatch.groupValues[2].trim().trim('"', '\'')
            return MarkdownRuleExpr.NotEquals(field, value)
        }

        // Default: Truthy field presence
        return MarkdownRuleExpr.Truthy(cleanField(expr))
    }

    private fun splitTopLevel(input: String, delimiter: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var inQuotes = false
        var quoteChar = ' '
        var escaped = false
        var lastIdx = 0
        var i = 0
        val isWord = delimiter.all { it.isLetter() }
        while (i < input.length) {
            val ch = input[i]
            if (escaped) {
                escaped = false
                i++
                continue
            }
            if (ch == '\\' && inQuotes) {
                escaped = true
                i++
                continue
            }
            if (inQuotes) {
                if (ch == quoteChar) {
                    inQuotes = false
                }
                i++
                continue
            }
            if (ch == '"' || ch == '\'') {
                inQuotes = true
                quoteChar = ch
                i++
                continue
            }
            if (ch == '(' || ch == '[') depth++
            else if (ch == ')' || ch == ']') depth--
            else if (depth == 0) {
                var matched = false
                if (isWord) {
                    if (input.regionMatches(i, delimiter, 0, delimiter.length, ignoreCase = true)) {
                        val beforeOk = i == 0 || !input[i - 1].isLetterOrDigit()
                        val afterIdx = i + delimiter.length
                        val afterOk = afterIdx >= input.length || !input[afterIdx].isLetterOrDigit()
                        if (beforeOk && afterOk) {
                            matched = true
                        }
                    }
                } else {
                    if (input.startsWith(delimiter, i)) {
                        matched = true
                    }
                }

                if (matched) {
                    result.add(input.substring(lastIdx, i).trim())
                    i += delimiter.length
                    lastIdx = i
                    continue
                }
            }
            i++
        }
        if (lastIdx < input.length) {
            result.add(input.substring(lastIdx).trim())
        }
        return if (result.isEmpty()) listOf(input) else result
    }
}
