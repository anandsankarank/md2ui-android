package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownVariable

/**
 * Validates form inputs against declared validation rules.
 * Mirrors Swift AMarkdownUI MarkdownFormValidator.
 */
object MarkdownFormValidator {

    fun collectInputs(blocks: List<MarkdownBlockType>): List<MarkdownInput> {
        val result = mutableListOf<MarkdownInput>()
        fun walk(list: List<MarkdownBlockType>) {
            for (block in list) {
                when (block) {
                    is MarkdownBlockType.InputBlock -> result.add(block.input)
                    is MarkdownBlockType.GroupBlock -> walk(block.children)
                    is MarkdownBlockType.ConditionalBlock -> {
                        walk(block.trueChildren)
                        walk(block.elseChildren)
                    }
                    is MarkdownBlockType.SwitchBlock -> {
                        block.branches.forEach { walk(it.children) }
                        walk(block.defaultChildren)
                    }
                    is MarkdownBlockType.AccordionBlock -> walk(block.children)
                    is MarkdownBlockType.BlockquoteBlock -> walk(block.children)
                    is MarkdownBlockType.ListBlock -> block.items.forEach { walk(it.content) }
                    is MarkdownBlockType.LoopBlock -> walk(block.templateChildren)
                    else -> {}
                }
            }
        }
        walk(blocks)
        return result
    }

    private val EMAIL_REGEX = Regex("""^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$""")
    private val PHONE_REGEX = Regex("""^\+?[\d\s\-().]{7,20}$""")

    fun validate(
        variables: List<String>,
        values: Map<String, MarkdownVariable>,
        allInputs: List<MarkdownInput>,
        documentRules: List<com.amdui.entity.MarkdownRule> = emptyList()
    ): Map<String, String> {
        val targetInputs = if (variables.isEmpty()) {
            allInputs
        } else {
            val varSet = variables.toSet()
            allInputs.filter { varSet.contains(it.id) || varSet.contains(it.inputId) }
        }

        val errors = mutableMapOf<String, String>()
        for (input in targetInputs) {
            val errKey = input.inputId
            if (errors.containsKey(errKey)) continue

            for (rule in input.validationRules) {
                if (rule.failsIf.evaluate(values)) {
                    errors[errKey] = rule.errorMessage
                    break
                }
            }

            if (!errors.containsKey(errKey)) {
                for (docRule in documentRules) {
                    if (docRule.field == input.id || docRule.field == input.inputId) {
                        if (docRule.expression?.evaluate(values) == true) {
                            errors[errKey] = docRule.errorMessage
                            break
                        }
                    }
                }
            }

            if (!errors.containsKey(errKey)) {
                val rawVal = (values[errKey] ?: values[input.id])?.asString()?.trim() ?: ""
                if (rawVal.isNotEmpty()) {
                    val effectiveType = input.type
                    val attrType = input.attributes["type"]?.lowercase()
                    if (effectiveType == MarkdownInput.InputType.Email || attrType == "email") {
                        if (!EMAIL_REGEX.matches(rawVal)) {
                            errors[errKey] = "Invalid email address"
                        }
                    } else if (effectiveType == MarkdownInput.InputType.Phone || attrType == "phone" || attrType == "tel") {
                        val digitCount = rawVal.count { it.isDigit() }
                        if (!PHONE_REGEX.matches(rawVal) || digitCount < 7) {
                            errors[errKey] = "Invalid phone number"
                        }
                    }
                }
            }
        }

        for (docRule in documentRules) {
            val field = docRule.field
            if (errors.containsKey(field)) continue
            if (variables.isNotEmpty() && !variables.contains(field)) continue
            if (docRule.expression?.evaluate(values) == true) {
                errors[field] = docRule.errorMessage
            }
        }

        return errors
    }
}
