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

    /**
     * Collects only inputs residing in currently active conditional branches (RFC §7.2).
     */
    fun collectActiveInputs(
        blocks: List<MarkdownBlockType>,
        values: Map<String, MarkdownVariable>
    ): List<MarkdownInput> {
        val result = mutableListOf<MarkdownInput>()
        fun walk(list: List<MarkdownBlockType>) {
            for (block in list) {
                when (block) {
                    is MarkdownBlockType.InputBlock -> result.add(block.input)
                    is MarkdownBlockType.GroupBlock -> {
                        val ifCond = block.attributes["if"]
                        val unlessCond = block.attributes["unless"]
                        val isVisible = when {
                            ifCond != null -> MarkdownRuleExprParser.parse(ifCond).evaluate(values)
                            unlessCond != null -> !MarkdownRuleExprParser.parse(unlessCond).evaluate(values)
                            else -> true
                        }
                        if (isVisible) {
                            walk(block.children)
                        }
                    }
                    is MarkdownBlockType.ConditionalBlock -> {
                        if (MarkdownRuleExprParser.parse(block.condition).evaluate(values)) {
                            walk(block.trueChildren)
                        } else {
                            walk(block.elseChildren)
                        }
                    }
                    is MarkdownBlockType.SwitchBlock -> {
                        val switchRaw = values[block.variable]?.asString()
                            ?: values[block.variable.removePrefix("@").removePrefix("$")]?.asString()
                            ?: ""
                        val matchedBranch = block.branches.firstOrNull { branch ->
                            branch.caseValue.split(',').any { it.trim().trim('"', '\'').equals(switchRaw, ignoreCase = true) }
                        }
                        if (matchedBranch != null) {
                            walk(matchedBranch.children)
                        } else {
                            walk(block.defaultChildren)
                        }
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
        documentRules: List<com.amdui.entity.MarkdownRule> = emptyList(),
        blocks: List<MarkdownBlockType> = emptyList()
    ): Map<String, String> {
        val activeInputs = if (blocks.isNotEmpty()) {
            collectActiveInputs(blocks, values)
        } else {
            allInputs
        }
        val inactiveFieldIds: Set<String> = if (blocks.isNotEmpty()) {
            val activeIds = activeInputs.flatMap { listOf(it.id, it.inputId) }.toSet()
            allInputs.flatMap { listOf(it.id, it.inputId) }.filter { !activeIds.contains(it) }.toSet()
        } else {
            emptySet()
        }

        val targetInputs = if (variables.isEmpty()) {
            activeInputs
        } else {
            val varSet = variables.toSet()
            activeInputs.filter { varSet.contains(it.id) || varSet.contains(it.inputId) }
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
                    val attrType = (input.attributes["type"] ?: input.attributes["typeof"])?.lowercase()
                    if (effectiveType == MarkdownInput.InputType.Email || attrType == "email") {
                        if (!EMAIL_REGEX.matches(rawVal)) {
                            errors[errKey] = "Please enter a valid email address"
                        }
                    } else if (effectiveType == MarkdownInput.InputType.Phone || attrType == "phone" || attrType == "tel") {
                        val digitCount = rawVal.count { it.isDigit() }
                        if (!PHONE_REGEX.matches(rawVal) || digitCount < 7) {
                            errors[errKey] = "Please enter a valid phone number"
                        }
                    }
                }
            }
        }

        for (docRule in documentRules) {
            val field = docRule.field
            if (inactiveFieldIds.contains(field)) continue
            if (errors.containsKey(field)) continue
            if (variables.isNotEmpty() && !variables.contains(field)) continue
            if (docRule.expression?.evaluate(values) == true) {
                errors[field] = docRule.errorMessage
            }
        }

        return errors
    }
}
