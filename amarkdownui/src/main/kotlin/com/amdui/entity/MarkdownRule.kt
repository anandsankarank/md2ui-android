package com.amdui.entity

/**
 * Validation rule model compiled from `/// field: rule -> "error"`.
 */
data class MarkdownRule(
    val field: String,
    val expression: MarkdownRuleExpr,
    val errorMessage: String,
    val isWarning: Boolean = false
) {
    fun validate(state: Map<String, MarkdownVariable>): String? {
        val isValid = expression.evaluate(state)
        return if (!isValid) errorMessage else null
    }
}
