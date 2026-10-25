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
                    is MarkdownVariable.StringVal -> v.value.isNotEmpty()
                    is MarkdownVariable.NumberVal -> true
                    is MarkdownVariable.ArrayVal -> v.items.isNotEmpty()
                    is MarkdownVariable.ObjectVal -> v.properties.isNotEmpty()
                    is MarkdownVariable.DateVal -> true
                }
            }
        }
        is Equals -> {
            val v = state[field]
            when (v) {
                is MarkdownVariable.ArrayVal -> {
                    val valueTokens = if (value.contains(",") || (value.startsWith("[") && value.endsWith("]"))) {
                        value.trim().trim('[', ']').split(",").map { it.trim().trim('"', '\'') }
                    } else {
                        listOf(value.trim().trim('"', '\''))
                    }
                    v.items.any { item -> valueTokens.any { it.equals(item.asString(), ignoreCase = true) } }
                }
                else -> {
                    val rawStr = v?.asString() ?: ""
                    if (value.startsWith("[") && value.endsWith("]")) {
                        val tokens = value.substring(1, value.length - 1).split(",").map { it.trim().trim('"', '\'') }
                        tokens.any { it.equals(rawStr, ignoreCase = true) }
                    } else {
                        rawStr.equals(value, ignoreCase = true)
                    }
                }
            }
        }
        is NotEquals -> {
            val v = state[field]
            when (v) {
                is MarkdownVariable.ArrayVal -> {
                    val valueTokens = if (value.contains(",") || (value.startsWith("[") && value.endsWith("]"))) {
                        value.trim().trim('[', ']').split(",").map { it.trim().trim('"', '\'') }
                    } else {
                        listOf(value.trim().trim('"', '\''))
                    }
                    v.items.none { item -> valueTokens.any { it.equals(item.asString(), ignoreCase = true) } }
                }
                else -> {
                    val rawStr = v?.asString() ?: ""
                    if (value.startsWith("[") && value.endsWith("]")) {
                        val tokens = value.substring(1, value.length - 1).split(",").map { it.trim().trim('"', '\'') }
                        tokens.none { it.equals(rawStr, ignoreCase = true) }
                    } else {
                        !rawStr.equals(value, ignoreCase = true)
                    }
                }
            }
        }
        is EqualsField -> {
            val lhsVal = state[lhsField]?.asString() ?: ""
            val rhsVal = state[rhsField]?.asString() ?: ""
            lhsVal == rhsVal
        }
        is NotEqualsField -> {
            val lhsVal = state[lhsField]?.asString() ?: ""
            val rhsVal = state[rhsField]?.asString() ?: ""
            lhsVal != rhsVal
        }
        is InSet -> {
            val v = state[field]
            when (v) {
                is MarkdownVariable.ArrayVal -> v.items.any { item -> values.any { it.equals(item.asString(), ignoreCase = true) } }
                else -> values.any { it.equals(v?.asString() ?: "", ignoreCase = true) }
            }
        }
        is NotInSet -> {
            val v = state[field]
            when (v) {
                is MarkdownVariable.ArrayVal -> v.items.none { item -> values.any { it.equals(item.asString(), ignoreCase = true) } }
                else -> values.none { it.equals(v?.asString() ?: "", ignoreCase = true) }
            }
        }
        is RegexMatch -> {
            val v = state[field]?.asString() ?: ""
            Regex(pattern).containsMatchIn(v)
        }
        is RegexNotMatch -> {
            val v = state[field]?.asString() ?: ""
            !Regex(pattern).containsMatchIn(v)
        }
        is NumericLT -> (state[field]?.asNumber() ?: 0.0) < value
        is NumericGT -> (state[field]?.asNumber() ?: 0.0) > value
        is NumericLTE -> (state[field]?.asNumber() ?: 0.0) <= value
        is NumericGTE -> (state[field]?.asNumber() ?: 0.0) >= value

        is CountEQ -> getCount(state[field]) == count
        is CountNEQ -> getCount(state[field]) != count
        is CountLT -> getCount(state[field]) < count
        is CountGT -> getCount(state[field]) > count
        is CountLTE -> getCount(state[field]) <= count
        is CountGTE -> getCount(state[field]) >= count
    }

    private fun getCount(variable: MarkdownVariable?): Int = when (variable) {
        null -> 0
        is MarkdownVariable.ArrayVal -> variable.items.size
        is MarkdownVariable.StringVal -> variable.value.length
        is MarkdownVariable.ObjectVal -> variable.properties.size
        else -> 1
    }

    private fun resolveField(field: String, state: Map<String, MarkdownVariable>): MarkdownVariable? {
        val clean = field.trim().removePrefix("@").removePrefix("$")
        state[clean]?.let { return it }
        if (clean.contains('[') && clean.contains(']')) {
            return com.amdui.parser.MarkdownArrayActionEngine.resolvePath(clean, state)
        }
        return state.entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.value
    }
}
