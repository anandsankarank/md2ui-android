package com.amdui.entity

/**
 * Unified AST for validation rules (`///`) and conditional blocks (`|||`).
 * Evaluates live against a map of [MarkdownVariable].
 */
sealed class MarkdownRuleExpr {
    data class And(val lhs: MarkdownRuleExpr, val rhs: MarkdownRuleExpr) : MarkdownRuleExpr()
    data class Or(val lhs: MarkdownRuleExpr, val rhs: MarkdownRuleExpr) : MarkdownRuleExpr()
    data class Not(val expr: MarkdownRuleExpr) : MarkdownRuleExpr()
    data class Truthy(val field: String) : MarkdownRuleExpr()
    data class Literal(val value: Boolean) : MarkdownRuleExpr()

    data class Equals(val field: String, val value: String) : MarkdownRuleExpr()
    data class NotEquals(val field: String, val value: String) : MarkdownRuleExpr()
    data class EqualsField(val lhsField: String, val rhsField: String) : MarkdownRuleExpr()
    data class NotEqualsField(val lhsField: String, val rhsField: String) : MarkdownRuleExpr()

    data class InSet(val field: String, val values: List<String>) : MarkdownRuleExpr()
    data class NotInSet(val field: String, val values: List<String>) : MarkdownRuleExpr()

    data class RegexMatch(val field: String, val pattern: String) : MarkdownRuleExpr()
    data class RegexNotMatch(val field: String, val pattern: String) : MarkdownRuleExpr()

    data class NumericLT(val field: String, val value: Double) : MarkdownRuleExpr()
    data class NumericGT(val field: String, val value: Double) : MarkdownRuleExpr()
    data class NumericLTE(val field: String, val value: Double) : MarkdownRuleExpr()
    data class NumericGTE(val field: String, val value: Double) : MarkdownRuleExpr()

    data class CountEQ(val field: String, val count: Int) : MarkdownRuleExpr()
    data class CountNEQ(val field: String, val count: Int) : MarkdownRuleExpr()
    data class CountLT(val field: String, val count: Int) : MarkdownRuleExpr()
    data class CountGT(val field: String, val count: Int) : MarkdownRuleExpr()
    data class CountLTE(val field: String, val count: Int) : MarkdownRuleExpr()
    data class CountGTE(val field: String, val count: Int) : MarkdownRuleExpr()
    data class LengthCompare(val lhsField: String, val op: String, val rhsField: String) : MarkdownRuleExpr()

    fun referencedFields(): Set<String> = when (this) {
        is And -> lhs.referencedFields() + rhs.referencedFields()
        is Or -> lhs.referencedFields() + rhs.referencedFields()
        is Not -> expr.referencedFields()
        is Literal -> emptySet()
        is Truthy -> if (field.isNotEmpty() && !field.equals("true", ignoreCase = true) && !field.equals("false", ignoreCase = true)) setOf(field) else emptySet()
        is Equals -> setOf(field)
        is NotEquals -> setOf(field)
        is EqualsField -> setOf(lhsField, rhsField)
        is NotEqualsField -> setOf(lhsField, rhsField)
        is InSet -> setOf(field)
        is NotInSet -> setOf(field)
        is RegexMatch -> setOf(field)
        is RegexNotMatch -> setOf(field)
        is NumericLT -> setOf(field)
        is NumericGT -> setOf(field)
        is NumericLTE -> setOf(field)
        is NumericGTE -> setOf(field)
        is CountEQ -> setOf(field)
        is CountNEQ -> setOf(field)
        is CountLT -> setOf(field)
        is CountGT -> setOf(field)
        is CountLTE -> setOf(field)
        is CountGTE -> setOf(field)
        is LengthCompare -> setOf(lhsField, rhsField)
    }

    /**
     * Evaluates the expression against the provided state map.
     */
    fun evaluate(state: Map<String, MarkdownVariable>): Boolean = when (this) {
        is Literal -> value
        is And -> lhs.evaluate(state) && rhs.evaluate(state)
        is Or -> lhs.evaluate(state) || rhs.evaluate(state)
        is Not -> !expr.evaluate(state)
        is Truthy -> {
            if (field.equals("true", ignoreCase = true)) true
            else if (field.equals("false", ignoreCase = true)) false
            else {
                when (val v = resolveField(field, state)) {
                    null -> false
                    is MarkdownVariable.BoolVal -> v.value
                    is MarkdownVariable.StringVal -> v.value.isNotEmpty() && !v.value.equals("false", ignoreCase = true) && v.value != "0"
                    is MarkdownVariable.NumberVal -> v.value != 0.0
                    is MarkdownVariable.ArrayVal -> v.items.isNotEmpty()
                    is MarkdownVariable.ObjectVal -> v.properties.isNotEmpty()
                    is MarkdownVariable.DateVal -> true
                }
            }
        }
        is Equals -> {
            val v = resolveField(field, state)
            val expectedVal = value.trim('\'', '"')
            val otherField = resolveField(expectedVal, state)
            if (otherField != null) {
                val s1 = v?.asString()?.trim('\'', '"') ?: ""
                val s2 = otherField.asString().trim('\'', '"')
                s1.equals(s2, ignoreCase = true)
            } else {
                when (v) {
                    is MarkdownVariable.ArrayVal -> {
                        val valueTokens = if (value.contains(",") || (value.startsWith("[") && value.endsWith("]"))) {
                            value.trim().trim('[', ']').split(",").map { it.trim().trim('"', '\'') }
                        } else {
                            listOf(expectedVal)
                        }
                        v.items.any { item -> valueTokens.any { it.equals(item.asString().trim('\'', '"'), ignoreCase = true) } }
                    }
                    is MarkdownVariable.NumberVal -> {
                        val num = expectedVal.toDoubleOrNull()
                        if (num != null) v.value == num else v.asString() == expectedVal
                    }
                    is MarkdownVariable.BoolVal -> {
                        val b = expectedVal.toBooleanStrictOrNull()
                        if (b != null) v.value == b else v.asString() == expectedVal
                    }
                    else -> {
                        val rawStr = v?.asString()?.trim('\'', '"') ?: ""
                        if (value.startsWith("[") && value.endsWith("]")) {
                            val tokens = value.substring(1, value.length - 1).split(",").map { it.trim().trim('"', '\'') }
                            tokens.any { it.equals(rawStr, ignoreCase = true) }
                        } else {
                            rawStr.equals(expectedVal, ignoreCase = true)
                        }
                    }
                }
            }
        }
        is NotEquals -> {
            val v = resolveField(field, state)
            val expectedVal = value.trim('\'', '"')
            val otherField = resolveField(expectedVal, state)
            if (otherField != null) {
                val s1 = v?.asString()?.trim('\'', '"') ?: ""
                val s2 = otherField.asString().trim('\'', '"')
                !s1.equals(s2, ignoreCase = true)
            } else {
                when (v) {
                    is MarkdownVariable.ArrayVal -> {
                        val valueTokens = if (value.contains(",") || (value.startsWith("[") && value.endsWith("]"))) {
                            value.trim().trim('[', ']').split(",").map { it.trim().trim('"', '\'') }
                        } else {
                            listOf(expectedVal)
                        }
                        v.items.none { item -> valueTokens.any { it.equals(item.asString().trim('\'', '"'), ignoreCase = true) } }
                    }
                    is MarkdownVariable.NumberVal -> {
                        val num = expectedVal.toDoubleOrNull()
                        if (num != null) v.value != num else v.asString() != expectedVal
                    }
                    is MarkdownVariable.BoolVal -> {
                        val b = expectedVal.toBooleanStrictOrNull()
                        if (b != null) v.value != b else v.asString() != expectedVal
                    }
                    else -> {
                        val rawStr = v?.asString()?.trim('\'', '"') ?: ""
                        if (value.startsWith("[") && value.endsWith("]")) {
                            val tokens = value.substring(1, value.length - 1).split(",").map { it.trim().trim('"', '\'') }
                            tokens.none { it.equals(rawStr, ignoreCase = true) }
                        } else {
                            !rawStr.equals(expectedVal, ignoreCase = true)
                        }
                    }
                }
            }
        }
        is EqualsField -> {
            val lhsVal = resolveField(lhsField, state)?.asString()?.trim('\'', '"') ?: ""
            val rhsVal = resolveField(rhsField, state)?.asString()?.trim('\'', '"') ?: ""
            lhsVal.equals(rhsVal, ignoreCase = true)
        }
        is NotEqualsField -> {
            val lhsVal = resolveField(lhsField, state)?.asString()?.trim('\'', '"') ?: ""
            val rhsVal = resolveField(rhsField, state)?.asString()?.trim('\'', '"') ?: ""
            !lhsVal.equals(rhsVal, ignoreCase = true)
        }
        is InSet -> {
            val v = resolveField(field, state)
            when (v) {
                is MarkdownVariable.ArrayVal -> v.items.any { item -> values.any { it.equals(item.asString().trim('\'', '"'), ignoreCase = true) } }
                else -> {
                    val raw = v?.asString()?.trim('\'', '"') ?: ""
                    values.any { it.trim('\'', '"').equals(raw, ignoreCase = true) }
                }
            }
        }
        is NotInSet -> {
            val v = resolveField(field, state)
            when (v) {
                is MarkdownVariable.ArrayVal -> v.items.none { item -> values.any { it.equals(item.asString().trim('\'', '"'), ignoreCase = true) } }
                else -> {
                    val raw = v?.asString()?.trim('\'', '"') ?: ""
                    values.none { it.trim('\'', '"').equals(raw, ignoreCase = true) }
                }
            }
        }
        is RegexMatch -> {
            val v = resolveField(field, state)?.asString() ?: ""
            Regex(pattern).containsMatchIn(v)
        }
        is RegexNotMatch -> {
            val v = resolveField(field, state)?.asString() ?: ""
            if (v.isEmpty()) false else !Regex(pattern).containsMatchIn(v)
        }
        is NumericLT -> (resolveField(field, state)?.asNumber() ?: 0.0) < value
        is NumericGT -> (resolveField(field, state)?.asNumber() ?: 0.0) > value
        is NumericLTE -> (resolveField(field, state)?.asNumber() ?: 0.0) <= value
        is NumericGTE -> (resolveField(field, state)?.asNumber() ?: 0.0) >= value

        is CountEQ -> getCount(resolveField(field, state)) == count
        is CountNEQ -> getCount(resolveField(field, state)) != count
        is CountLT -> getCount(resolveField(field, state)) < count
        is CountGT -> getCount(resolveField(field, state)) > count
        is CountLTE -> getCount(resolveField(field, state)) <= count
        is CountGTE -> getCount(resolveField(field, state)) >= count

        is LengthCompare -> {
            val lLen = getCount(resolveField(lhsField, state))
            val rLen = getCount(resolveField(rhsField, state))
            when (op) {
                "<" -> lLen < rLen
                "<=" -> lLen <= rLen
                ">" -> lLen > rLen
                ">=" -> lLen >= rLen
                "==" -> lLen == rLen
                "!=" -> lLen != rLen
                else -> false
            }
        }
    }

    private fun getCount(variable: MarkdownVariable?): Int = when (variable) {
        null -> 0
        is MarkdownVariable.ArrayVal -> variable.items.size
        is MarkdownVariable.StringVal -> variable.value.length
        is MarkdownVariable.ObjectVal -> variable.properties.size
        else -> 1
    }

    private fun resolveField(field: String, state: Map<String, MarkdownVariable>): MarkdownVariable? {
        val trimmed = field.trim()
        state[trimmed]?.let { return it }
        val clean = trimmed.removePrefix("@").removePrefix("$")
        state[clean]?.let { return it }
        state["$$clean"]?.let { return it }
        state["@$clean"]?.let { return it }
        if (clean.contains('[') && clean.contains(']')) {
            return com.amdui.parser.MarkdownArrayActionEngine.resolvePath(clean, state)
        }
        state.entries.firstOrNull {
            val k = it.key.removePrefix("@").removePrefix("$")
            k.equals(clean, ignoreCase = true)
        }?.value?.let { return it }
        if (com.amdui.parser.MarkdownArithmeticEvaluator.hasArithmeticOperators(clean)) {
            val num = com.amdui.parser.MarkdownArithmeticEvaluator.evaluate(clean, state)
            if (num != null) return MarkdownVariable.NumberVal(num)
        }
        return null
    }
}
