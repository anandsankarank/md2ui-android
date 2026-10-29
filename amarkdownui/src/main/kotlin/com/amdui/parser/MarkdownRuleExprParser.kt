package com.amdui.parser

import com.amdui.entity.MarkdownRuleExpr

/**
 * Parses rule expressions and conditional expressions into [MarkdownRuleExpr].
 */
object MarkdownRuleExprParser {

    fun parse(raw: String): MarkdownRuleExpr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return MarkdownRuleExpr.Truthy("")

        if (trimmed.equals("true", ignoreCase = true)) return MarkdownRuleExpr.Literal(true)
        if (trimmed.equals("false", ignoreCase = true)) return MarkdownRuleExpr.Literal(false)

        // Check for logical OR (outside parentheses)
        val orParts = splitTopLevel(trimmed, "||")
        if (orParts.size > 1) {
            return orParts.map { parse(it) }
                .reduce { acc, expr -> MarkdownRuleExpr.Or(acc, expr) }
        }
        val orWordParts = splitTopLevel(trimmed, "or")
        if (orWordParts.size > 1) {
            return orWordParts.map { parse(it) }
                .reduce { acc, expr -> MarkdownRuleExpr.Or(acc, expr) }
        }

        // Check for logical AND (outside parentheses)
        val andParts = splitTopLevel(trimmed, "&&")
        if (andParts.size > 1) {
            return andParts.map { parse(it) }
                .reduce { acc, expr -> MarkdownRuleExpr.And(acc, expr) }
        }
        val andWordParts = splitTopLevel(trimmed, "and")
        if (andWordParts.size > 1) {
            return andWordParts.map { parse(it) }
                .reduce { acc, expr -> MarkdownRuleExpr.And(acc, expr) }
        }

        // Check for NOT
        if (trimmed.startsWith("not ", ignoreCase = true)) {
            return MarkdownRuleExpr.Not(parse(trimmed.substring(4).trim()))
        }
        if (trimmed.startsWith("!") && !trimmed.startsWith("!=")) {
            return MarkdownRuleExpr.Not(parse(trimmed.substring(1).trim()))
        }

        // Check for empty(field)
        if (trimmed.startsWith("empty(") && trimmed.endsWith(")")) {
            val inner = trimmed.substring(6, trimmed.length - 1).trim()
            return MarkdownRuleExpr.Not(MarkdownRuleExpr.Truthy(inner))
        }

        // Parentheses unwrap
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            return parse(trimmed.substring(1, trimmed.length - 1).trim())
        }

        // Comparisons
        return parseComparison(trimmed)
    }

    private fun parseComparison(expr: String): MarkdownRuleExpr {
        // Cross-field equality: field == @other
        if (expr.contains("== @") || expr.contains("==@")) {
            val parts = expr.split(Regex("""==\s*@"""))
            return MarkdownRuleExpr.EqualsField(parts[0].trim(), parts[1].trim())
        }
        if (expr.contains("!= @") || expr.contains("!=@")) {
            val parts = expr.split(Regex("""!=\s*@"""))
            return MarkdownRuleExpr.NotEqualsField(parts[0].trim(), parts[1].trim())
        }

        // Selection count: field# >= n, field# <= n, field# == n, field# != n, field# > n, field# < n
        val countRegex = Regex("""^([\w$.]+)#\s*(>=|<=|==|!=|>|<)\s*(\d+)$""")
        val countMatch = countRegex.matchEntire(expr)
        if (countMatch != null) {
            val field = countMatch.groupValues[1]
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

        // InSet: field in [a, b, c] or field = [a, b, c]
        val inSetRegex = Regex("""^([\w$.]+)\s*(?:in|=)\s*\[(.*)\]$""", RegexOption.IGNORE_CASE)
        val inSetMatch = inSetRegex.matchEntire(expr)
        if (inSetMatch != null) {
            val field = inSetMatch.groupValues[1]
            val items = inSetMatch.groupValues[2].split(',').map { it.trim().trim('"', '\'') }
            return MarkdownRuleExpr.InSet(field, items)
        }

        // Regex: field ~= pattern
        if (expr.contains("~=")) {
            val parts = expr.split("~=")
            return MarkdownRuleExpr.RegexMatch(parts[0].trim(), parts[1].trim().trim('"', '\'', '/'))
        }

        // Numeric >=, <=, >, <
        val numRegex = Regex("""^([\w$.]+)\s*(>=|<=|>|<)\s*([\d.]+)$""")
        val numMatch = numRegex.matchEntire(expr)
        if (numMatch != null) {
            val field = numMatch.groupValues[1]
            val op = numMatch.groupValues[2]
            val num = numMatch.groupValues[3].toDouble()
            return when (op) {
                ">=" -> MarkdownRuleExpr.NumericGTE(field, num)
                "<=" -> MarkdownRuleExpr.NumericLTE(field, num)
                ">" -> MarkdownRuleExpr.NumericGT(field, num)
                "<" -> MarkdownRuleExpr.NumericLT(field, num)
                else -> MarkdownRuleExpr.NumericGTE(field, num)
            }
        }

        // Equality: field == "val" or field = "val"
        val eqRegex = Regex("""^([\w$.]+)\s*(?:==|=)\s*(.+)$""")
        val eqMatch = eqRegex.matchEntire(expr)
        if (eqMatch != null) {
            val field = eqMatch.groupValues[1]
            val value = eqMatch.groupValues[2].trim().trim('"', '\'')
            return MarkdownRuleExpr.Equals(field, value)
        }

        // Inequality: field != "val"
        val neqRegex = Regex("""^([\w$.]+)\s*!=\s*(.+)$""")
        val neqMatch = neqRegex.matchEntire(expr)
        if (neqMatch != null) {
            val field = neqMatch.groupValues[1]
            val value = neqMatch.groupValues[2].trim().trim('"', '\'')
            return MarkdownRuleExpr.NotEquals(field, value)
        }

        // Default: Truthy field presence
        return MarkdownRuleExpr.Truthy(expr.trim())
    }

    private fun splitTopLevel(input: String, delimiter: String): List<String> {
        val result = mutableListOf<String>()
        var depth = 0
        var lastIdx = 0
        var i = 0
        val isWord = delimiter.all { it.isLetter() }
        while (i < input.length) {
            val ch = input[i]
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
