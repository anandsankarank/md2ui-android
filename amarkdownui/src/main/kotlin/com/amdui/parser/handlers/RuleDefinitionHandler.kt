package com.amdui.parser.handlers

import com.amdui.entity.MarkdownRule
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownRuleExprParser

/**
 * Handles declarative validation rules (`/// field: rule -> "error"`). Priority: 4.
 */
class RuleDefinitionHandler : MarkdownLineHandler {
    override val priority: Int = 5

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("///")
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim().substring(3).trim()
        val colonIndex = trimmed.indexOf(':')
        if (colonIndex == -1) return

        val field = trimmed.substring(0, colonIndex).trim()
        val rest = trimmed.substring(colonIndex + 1).trim()

        val arrowIndex = rest.indexOf("->")
        val (ruleStr, errorMsg) = if (arrowIndex != -1) {
            val r = rest.substring(0, arrowIndex).trim()
            val msg = rest.substring(arrowIndex + 2).trim().trim('"', '\'')
            r to msg
        } else {
            rest to "Invalid $field"
        }

        val expr = MarkdownRuleExprParser.parse(ruleStr, field)
        val rule = MarkdownRule(
            field = field,
            expression = expr,
            errorMessage = errorMsg
        )
        context.addRule(rule)
    }
}
