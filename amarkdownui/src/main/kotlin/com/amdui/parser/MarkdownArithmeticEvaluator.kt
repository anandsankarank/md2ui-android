package com.amdui.parser

import com.amdui.entity.MarkdownVariable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.round

/**
 * Recursive descent evaluator for arithmetic, conditional ternary, and case expressions.
 * 1:1 parity with Swift MarkdownArithmeticEvaluator.
 */
object MarkdownArithmeticEvaluator {

    fun evaluate(expr: String, state: Map<String, MarkdownVariable>): Double? {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return null

        val variable = state[trimmed] ?: state.entries.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }?.value
        if (variable != null) {
            val str = variable.asString()
            if (hasArithmeticOperators(str)) {
                return evaluate(str, state)
            } else {
                variable.asNumber()?.let { return it }
            }
        }

        if (!hasArithmeticOperators(trimmed)) {
            return trimmed.toDoubleOrNull()
        }

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty()) return null

        var pos = 0
        val result = parseExpression(tokens, getPos = { pos }, setPos = { pos = it }, state = state) ?: return null
        if (pos != tokens.size) return null
        return result.numericValue
    }

    fun evaluateString(expr: String, state: Map<String, MarkdownVariable>): String? {
        val trimmed = expr.trim()
        if (trimmed.isEmpty()) return null

        val variable = state[trimmed] ?: state.entries.firstOrNull { it.key.equals(trimmed, ignoreCase = true) }?.value
        if (variable != null) {
            val str = variable.asString()
            if (hasArithmeticOperators(str)) {
                return evaluateString(str, state)
            } else {
                return null
            }
        }

        if (!hasArithmeticOperators(trimmed)) {
            return null
        }

        val tokens = tokenize(trimmed)
        if (tokens.isEmpty()) return null

        var pos = 0
        val result = parseExpression(tokens, getPos = { pos }, setPos = { pos = it }, state = state) ?: return null
        if (pos != tokens.size) return null
        return result.stringValue
    }

    fun hasArithmeticOperators(expr: String): Boolean {
        val lower = expr.lowercase()
        if (lower.contains("+") || lower.contains("-") || lower.contains("*") || lower.contains("/") || lower.contains("%")) {
            return true
        }
        if (lower.contains(" mod ") || lower.startsWith("mod ") || lower.endsWith(" mod")) {
            return true
        }
        if (lower.contains("case(") || lower.contains("switch(") || lower.contains("round(") || lower.contains("floor(") || lower.contains("ceil(") || lower.contains("abs(")) {
            return true
        }
        if (lower.contains("?") && lower.contains(":")) {
            return true
        }
        if (lower.contains("==") || lower.contains("!=") || lower.contains("<=") || lower.contains(">=")) {
            return true
        }
        if (lower.contains("(") && lower.contains(")")) {
            return true
        }
        if (lower.contains(".count") || lower.contains(".length") || lower.contains(".completedcount") || lower.contains(".pendingcount")) {
            return true
        }
        return false
    }

    private sealed class Token {
        data class Number(val value: Double) : Token()
        data class StringVal(val value: String) : Token()
        data class Identifier(val name: String) : Token()
        object Plus : Token()
        object Minus : Token()
        object Multiply : Token()
        object Divide : Token()
        object Modulo : Token()
        object OpenParen : Token()
        object CloseParen : Token()
        object QuestionMark : Token()
        object Colon : Token()
        object Comma : Token()
        object Equals : Token()
        object NotEquals : Token()
        object LessThan : Token()
        object LessThanOrEqual : Token()
        object GreaterThan : Token()
        object GreaterThanOrEqual : Token()
    }

    private sealed class EvalValue {
        data class NumberVal(val value: Double) : EvalValue()
        data class StringVal(val value: String) : EvalValue()
        data class BoolVal(val value: Boolean) : EvalValue()

        val isTruthy: Boolean
            get() = when (this) {
                is BoolVal -> value
                is NumberVal -> value != 0.0
                is StringVal -> value.isNotEmpty() && !value.equals("false", ignoreCase = true)
            }

        val numericValue: Double?
            get() = when (this) {
                is NumberVal -> value
                is BoolVal -> if (value) 1.0 else 0.0
                is StringVal -> value.toDoubleOrNull()
            }

        val doubleValue: Double
            get() = numericValue ?: 0.0

        val stringValue: String
            get() = when (this) {
                is NumberVal -> if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()
                is BoolVal -> value.toString()
                is StringVal -> value
            }
    }

    private fun valuesEqual(a: EvalValue, b: EvalValue): Boolean {
        if (a is EvalValue.NumberVal && b is EvalValue.NumberVal) return a.value == b.value
        if (a is EvalValue.BoolVal && b is EvalValue.BoolVal) return a.value == b.value
        return a.stringValue == b.stringValue
    }

    private fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val chars = input.toCharArray()

        while (i < chars.size) {
            val ch = chars[i]

            if (ch.isWhitespace()) {
                i++
                continue
            }

            if (ch == '+') { tokens.add(Token.Plus); i++; continue }
            if (ch == '-') { tokens.add(Token.Minus); i++; continue }
            if (ch == '*') { tokens.add(Token.Multiply); i++; continue }
            if (ch == '/') { tokens.add(Token.Divide); i++; continue }
            if (ch == '%') { tokens.add(Token.Modulo); i++; continue }
            if (ch == '(') { tokens.add(Token.OpenParen); i++; continue }
            if (ch == ')') { tokens.add(Token.CloseParen); i++; continue }
            if (ch == '?') { tokens.add(Token.QuestionMark); i++; continue }
            if (ch == ':') { tokens.add(Token.Colon); i++; continue }
            if (ch == ',') { tokens.add(Token.Comma); i++; continue }

            if (ch == '=' && i + 1 < chars.size && chars[i + 1] == '=') {
                tokens.add(Token.Equals); i += 2; continue
            }
            if (ch == '!' && i + 1 < chars.size && chars[i + 1] == '=') {
                tokens.add(Token.NotEquals); i += 2; continue
            }
            if (ch == '<') {
                if (i + 1 < chars.size && chars[i + 1] == '=') {
                    tokens.add(Token.LessThanOrEqual); i += 2
                } else {
                    tokens.add(Token.LessThan); i++
                }
                continue
            }
            if (ch == '>') {
                if (i + 1 < chars.size && chars[i + 1] == '=') {
                    tokens.add(Token.GreaterThanOrEqual); i += 2
                } else {
                    tokens.add(Token.GreaterThan); i++
                }
                continue
            }

            // String literals
            if (ch == '"' || ch == '\'') {
                val quote = ch
                i++
                val start = i
                while (i < chars.size && chars[i] != quote) {
                    i++
                }
                val str = String(chars, start, i - start)
                if (i < chars.size && chars[i] == quote) i++
                tokens.add(Token.StringVal(str))
                continue
            }

            // Numbers
            if (ch.isDigit()) {
                val start = i
                while (i < chars.size && (chars[i].isDigit() || chars[i] == '.')) {
                    i++
                }
                val numStr = String(chars, start, i - start)
                numStr.toDoubleOrNull()?.let { tokens.add(Token.Number(it)) }
                continue
            }

            // Identifiers (including paths like tasks[id].isCompleted or tasks.count)
            if (ch.isLetter() || ch == '_' || ch == '$' || ch == '@') {
                val start = i
                var bracketDepth = 0
                while (i < chars.size) {
                    val c = chars[i]
                    if (c == '[') bracketDepth++
                    else if (c == ']') bracketDepth--
                    else if (bracketDepth == 0 && !c.isLetterOrDigit() && c != '_' && c != '$' && c != '@' && c != '.' && c != '-') {
                        break
                    }
                    i++
                }
                val ident = String(chars, start, i - start)
                if (ident.equals("mod", ignoreCase = true)) {
                    tokens.add(Token.Modulo)
                } else {
                    tokens.add(Token.Identifier(ident))
                }
                continue
            }

            i++
        }

        return tokens
    }

    private fun parseExpression(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? = parseTernary(tokens, getPos, setPos, state)

    private fun parseTernary(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        val condition = parseComparison(tokens, getPos, setPos, state) ?: return null

        if (getPos() < tokens.size && tokens[getPos()] is Token.QuestionMark) {
            setPos(getPos() + 1)
            val trueVal = parseExpression(tokens, getPos, setPos, state) ?: return null
            if (getPos() >= tokens.size || tokens[getPos()] !is Token.Colon) return null
            setPos(getPos() + 1)
            val falseVal = parseTernary(tokens, getPos, setPos, state) ?: return null
            return if (condition.isTruthy) trueVal else falseVal
        }

        return condition
    }

    private fun parseComparison(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        var left = parseAdditive(tokens, getPos, setPos, state) ?: return null

        while (getPos() < tokens.size) {
            when (tokens[getPos()]) {
                is Token.Equals -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(valuesEqual(left, right))
                }
                is Token.NotEquals -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(!valuesEqual(left, right))
                }
                is Token.LessThan -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(left.doubleValue < right.doubleValue)
                }
                is Token.LessThanOrEqual -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(left.doubleValue <= right.doubleValue)
                }
                is Token.GreaterThan -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(left.doubleValue > right.doubleValue)
                }
                is Token.GreaterThanOrEqual -> {
                    setPos(getPos() + 1)
                    val right = parseAdditive(tokens, getPos, setPos, state) ?: return null
                    left = EvalValue.BoolVal(left.doubleValue >= right.doubleValue)
                }
                else -> break
            }
        }

        return left
    }

    private fun parseAdditive(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        var left = parseMultiplicative(tokens, getPos, setPos, state) ?: return null

        while (getPos() < tokens.size) {
            val token = tokens[getPos()]
            if (token is Token.Plus) {
                setPos(getPos() + 1)
                val right = parseMultiplicative(tokens, getPos, setPos, state) ?: return null
                val l = left.numericValue ?: return null
                val r = right.numericValue ?: return null
                left = EvalValue.NumberVal(l + r)
            } else if (token is Token.Minus) {
                setPos(getPos() + 1)
                val right = parseMultiplicative(tokens, getPos, setPos, state) ?: return null
                val l = left.numericValue ?: return null
                val r = right.numericValue ?: return null
                left = EvalValue.NumberVal(l - r)
            } else {
                break
            }
        }

        return left
    }

    private fun parseMultiplicative(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        var left = parseUnary(tokens, getPos, setPos, state) ?: return null

        while (getPos() < tokens.size) {
            val token = tokens[getPos()]
            if (token is Token.Multiply) {
                setPos(getPos() + 1)
                val right = parseUnary(tokens, getPos, setPos, state) ?: return null
                val l = left.numericValue ?: return null
                val r = right.numericValue ?: return null
                left = EvalValue.NumberVal(l * r)
            } else if (token is Token.Divide) {
                setPos(getPos() + 1)
                val right = parseUnary(tokens, getPos, setPos, state) ?: return null
                val l = left.numericValue ?: return null
                val r = right.numericValue ?: return null
                left = EvalValue.NumberVal(if (r == 0.0) 0.0 else l / r)
            } else if (token is Token.Modulo) {
                setPos(getPos() + 1)
                val right = parseUnary(tokens, getPos, setPos, state) ?: return null
                val l = left.numericValue ?: return null
                val r = right.numericValue ?: return null
                left = EvalValue.NumberVal(if (r == 0.0) 0.0 else l % r)
            } else {
                break
            }
        }

        return left
    }

    private fun parseUnary(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        if (getPos() >= tokens.size) return null

        val token = tokens[getPos()]
        if (token is Token.Plus) {
            setPos(getPos() + 1)
            val v = parseUnary(tokens, getPos, setPos, state)?.numericValue ?: return null
            return EvalValue.NumberVal(v)
        } else if (token is Token.Minus) {
            setPos(getPos() + 1)
            val v = parseUnary(tokens, getPos, setPos, state)?.numericValue ?: return null
            return EvalValue.NumberVal(-v)
        }

        return parsePrimary(tokens, getPos, setPos, state)
    }

    private fun parsePrimary(
        tokens: List<Token>,
        getPos: () -> Int,
        setPos: (Int) -> Unit,
        state: Map<String, MarkdownVariable>
    ): EvalValue? {
        if (getPos() >= tokens.size) return null

        when (val token = tokens[getPos()]) {
            is Token.Number -> {
                setPos(getPos() + 1)
                return EvalValue.NumberVal(token.value)
            }
            is Token.StringVal -> {
                setPos(getPos() + 1)
                return EvalValue.StringVal(token.value)
            }
            is Token.OpenParen -> {
                setPos(getPos() + 1)
                val inner = parseExpression(tokens, getPos, setPos, state) ?: return null
                if (getPos() < tokens.size && tokens[getPos()] is Token.CloseParen) {
                    setPos(getPos() + 1)
                }
                return inner
            }
            is Token.Identifier -> {
                val name = token.name
                val lower = name.lowercase()

                // round(x), floor(x), ceil(x), abs(x)
                if ((lower == "round" || lower == "floor" || lower == "ceil" || lower == "abs") &&
                    getPos() + 1 < tokens.size && tokens[getPos() + 1] is Token.OpenParen) {
                    setPos(getPos() + 2) // consume name and (
                    val inner = parseExpression(tokens, getPos, setPos, state)
                    if (getPos() < tokens.size && tokens[getPos()] is Token.CloseParen) {
                        setPos(getPos() + 1)
                    }
                    val d = inner?.doubleValue ?: 0.0
                    return when (lower) {
                        "round" -> EvalValue.NumberVal(round(d))
                        "floor" -> EvalValue.NumberVal(floor(d))
                        "ceil" -> EvalValue.NumberVal(ceil(d))
                        "abs" -> EvalValue.NumberVal(abs(d))
                        else -> EvalValue.NumberVal(d)
                    }
                }

                // target.count or target.length
                if (lower.endsWith(".count") || lower.endsWith(".length")) {
                    val arrKey = if (lower.endsWith(".count")) name.dropLast(6) else name.dropLast(7)
                    val variable = state[arrKey] ?: state.entries.firstOrNull { it.key.equals(arrKey, ignoreCase = true) }?.value
                    setPos(getPos() + 1)
                    val count = when (variable) {
                        is MarkdownVariable.ArrayVal -> variable.items.size.toDouble()
                        is MarkdownVariable.StringVal -> variable.value.length.toDouble()
                        is MarkdownVariable.ObjectVal -> variable.properties.size.toDouble()
                        else -> 0.0
                    }
                    return EvalValue.NumberVal(count)
                }

                // target.completedCount / target.completedcount
                if (lower.endsWith(".completedcount")) {
                    val arrKey = name.dropLast(15)
                    val variable = state[arrKey] ?: state.entries.firstOrNull { it.key.equals(arrKey, ignoreCase = true) }?.value
                    setPos(getPos() + 1)
                    if (variable is MarkdownVariable.ArrayVal) {
                        val c = variable.items.count { item ->
                            if (item is MarkdownVariable.ObjectVal) {
                                val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                                return@count v?.asBoolean() == true
                            }
                            false
                        }
                        return EvalValue.NumberVal(c.toDouble())
                    }
                    return EvalValue.NumberVal(0.0)
                }

                // target.pendingCount / target.pendingcount
                if (lower.endsWith(".pendingcount")) {
                    val arrKey = name.dropLast(13)
                    val variable = state[arrKey] ?: state.entries.firstOrNull { it.key.equals(arrKey, ignoreCase = true) }?.value
                    setPos(getPos() + 1)
                    if (variable is MarkdownVariable.ArrayVal) {
                        val c = variable.items.count { item ->
                            if (item is MarkdownVariable.ObjectVal) {
                                val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                                return@count v?.asBoolean() == false
                            }
                            false
                        }
                        return EvalValue.NumberVal(c.toDouble())
                    }
                    return EvalValue.NumberVal(0.0)
                }

                // Subscript path: tasks[id].isCompleted
                if (name.contains("[") && name.contains("]")) {
                    val pathVal = MarkdownArrayActionEngine.resolvePath(name, state)
                    setPos(getPos() + 1)
                    if (pathVal != null) {
                        pathVal.asNumber()?.let { return EvalValue.NumberVal(it) }
                        if (pathVal is MarkdownVariable.BoolVal) return EvalValue.BoolVal(pathVal.value)
                        return EvalValue.StringVal(pathVal.asString())
                    }
                    return EvalValue.NumberVal(0.0)
                }

                // Variable lookup
                val variable = state[name] ?: state.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
                setPos(getPos() + 1)
                if (variable != null) {
                    val str = variable.asString()
                    if (hasArithmeticOperators(str)) {
                        val innerTokens = tokenize(str)
                        var innerPos = 0
                        if (innerTokens.isNotEmpty()) {
                            val innerResult = parseExpression(innerTokens, getPos = { innerPos }, setPos = { innerPos = it }, state = state)
                            if (innerResult != null) return innerResult
                        }
                    }
                    variable.asNumber()?.let { return EvalValue.NumberVal(it) }
                    if (variable is MarkdownVariable.BoolVal) return EvalValue.BoolVal(variable.value)
                    return EvalValue.StringVal(str)
                }

                return EvalValue.StringVal(name)
            }
            else -> return null
        }
    }
}
