package com.amdui.parser.handlers

import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler
import com.amdui.parser.MarkdownRuleExprParser
import com.amdui.ui.resolveInterpolation

/**
 * Handles template loop blocks (`~~~ items as item ... ~~~`). Priority: 2.
 * Supports recursive nested loops and expansion-time $loop metadata evaluation.
 * 1:1 architecture with Swift LoopHandler.
 */
class LoopHandler : MarkdownLineHandler, MarkdownResettableHandler, MarkdownFinalizableHandler {
    override val priority: Int = 3

    private var activeDataKey: String? = null
    private var activeAlias: String? = null
    private val templateLines = mutableListOf<String>()
    private var nestDepth = 0
    private var isExpanding = false

    private val loopBuiltins: Set<String> = setOf(
        "\$loop.index", "\$loop.index1", "\$loop.count",
        "\$loop.isFirst", "\$loop.isLast", "\$loop.isEven", "\$loop.isOdd",
        "loop.index", "loop.index1", "loop.count",
        "loop.isFirst", "loop.isLast", "loop.isEven", "loop.isOdd"
    )

    private sealed class TemplateNode {
        data class Line(val line: String) : TemplateNode()
        data class Loop(val key: String, val alias: String?, val body: List<TemplateNode>) : TemplateNode()
    }

    override fun reset() {
        activeDataKey = null
        activeAlias = null
        templateLines.clear()
        nestDepth = 0
        isExpanding = false
    }

    override fun finalize(context: MarkdownParserContext) {
        if (activeDataKey != null) {
            expandLoop(context)
            reset()
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        if (isExpanding) return false
        val trimmed = line.trim()
        return activeDataKey != null || (trimmed.startsWith("~~~") && trimmed.length > 3)
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        if (isExpanding) return
        val trimmed = line.trim()

        if (activeDataKey != null) {
            if (trimmed.startsWith("~~~")) {
                if (trimmed == "~~~") {
                    if (nestDepth > 0) {
                        nestDepth--
                        templateLines.add(line)
                        return
                    }
                    expandLoop(context)
                    reset()
                    return
                } else if (trimmed.length > 3) {
                    val rest = trimmed.substring(3).trim()
                    if (rest.isNotEmpty()) {
                        nestDepth++
                    }
                    templateLines.add(line)
                    return
                }
            }
            templateLines.add(line)
            return
        }

        if (trimmed.startsWith("~~~") && trimmed.length > 3) {
            val rest = trimmed.substring(3).trim()
            if (rest.isEmpty()) return

            val parts = rest.split(Regex("""\s+as\s+""", RegexOption.IGNORE_CASE))
            val key = parts[0].trim()
            val alias = if (parts.size > 1) parts[1].trim() else null
            if (key.isEmpty()) return

            context.closeImplicitBlocks()
            activeDataKey = key
            activeAlias = alias
            templateLines.clear()
            nestDepth = 0
        }
    }

    private fun expandLoop(context: MarkdownParserContext) {
        val dataKey = activeDataKey ?: return
        val records = context.parsedRecords[dataKey] ?: emptyList()
        isExpanding = true
        try {
            val nodes = parseTemplate(templateLines)
            val count = records.size
            val base = outerScopeState(context)
            for ((index, record) in records.withIndex()) {
                val itemState = buildItemState(base, record, activeAlias, index, count)
                expandNodes(nodes, itemState, context)
                context.closeImplicitBlocks()
            }
        } finally {
            isExpanding = false
        }
    }

    private fun outerScopeState(context: MarkdownParserContext): MutableMap<String, MarkdownVariable> {
        val state = mutableMapOf<String, MarkdownVariable>()
        for ((k, v) in context.variables) {
            state[k] = v
            state["@$k"] = v
            state["root.$k"] = v
        }
        return state
    }

    private fun buildItemState(
        baseState: Map<String, MarkdownVariable>,
        record: Map<String, MarkdownVariable>,
        alias: String?,
        index: Int,
        count: Int
    ): MutableMap<String, MarkdownVariable> {
        val state = baseState.toMutableMap()

        if (alias != null) {
            for ((k, v) in record) {
                if (k.isEmpty()) {
                    state[alias] = v
                } else {
                    state["$alias.$k"] = v
                }
            }
        } else {
            for ((k, v) in record) {
                if (k.isNotEmpty()) {
                    state[k] = v
                }
            }
        }

        val isFirst = index == 0
        val isLast = index == count - 1
        state["\$loop.index"]   = MarkdownVariable.NumberVal(index.toDouble())
        state["\$loop.index1"]  = MarkdownVariable.NumberVal((index + 1).toDouble())
        state["\$loop.count"]   = MarkdownVariable.NumberVal(count.toDouble())
        state["\$loop.isFirst"] = MarkdownVariable.BoolVal(isFirst)
        state["\$loop.isLast"]  = MarkdownVariable.BoolVal(isLast)
        state["\$loop.isEven"]  = MarkdownVariable.BoolVal(index % 2 == 0)
        state["\$loop.isOdd"]   = MarkdownVariable.BoolVal(index % 2 != 0)

        state["\$index"] = state["\$loop.index"]!!
        state["\$count"] = state["\$loop.count"]!!

        state["loop.index"]   = state["\$loop.index"]!!
        state["loop.index1"]  = state["\$loop.index1"]!!
        state["loop.count"]   = state["\$loop.count"]!!
        state["loop.isFirst"] = state["\$loop.isFirst"]!!
        state["loop.isLast"]  = state["\$loop.isLast"]!!
        state["loop.isEven"]  = state["\$loop.isEven"]!!
        state["loop.isOdd"]   = state["\$loop.isOdd"]!!

        return state
    }

    private fun resolveRecords(
        key: String,
        state: Map<String, MarkdownVariable>,
        context: MarkdownParserContext
    ): List<Map<String, MarkdownVariable>> {
        val value = state[key]
        if (value != null) {
            return value.asLoopRecords()
        }
        return context.parsedRecords[key] ?: emptyList()
    }

    private fun expandNodes(
        nodes: List<TemplateNode>,
        state: Map<String, MarkdownVariable>,
        context: MarkdownParserContext
    ) {
        var i = 0
        while (i < nodes.size) {
            when (val node = nodes[i]) {
                is TemplateNode.Line -> {
                    val trimmed = node.line.trim()
                    if (trimmed.startsWith("|||") && trimmed.length > 3) {
                        val exprStr = trimmed.substring(3).trim()
                        if (isLoopScopedExpression(exprStr, state)) {
                            val include = MarkdownRuleExprParser.parse(exprStr).evaluate(state)
                            val trueBranch = mutableListOf<TemplateNode>()
                            val falseBranch = mutableListOf<TemplateNode>()
                            var inElseBranch = false
                            i++
                            while (i < nodes.size) {
                                val innerNode = nodes[i]
                                if (innerNode is TemplateNode.Line) {
                                    val innerTrimmed = innerNode.line.trim()
                                    if (innerTrimmed == "|||") break
                                    if (innerTrimmed == "else:") {
                                        inElseBranch = true
                                        i++
                                        continue
                                    }
                                }
                                if (inElseBranch) {
                                    falseBranch.add(innerNode)
                                } else {
                                    trueBranch.add(innerNode)
                                }
                                i++
                            }
                            expandNodes(if (include) trueBranch else falseBranch, state, context)
                        } else {
                            context.processLine(resolveInterpolation(node.line, state, forTemplate = true))
                        }
                    } else {
                        context.processLine(resolveInterpolation(node.line, state, forTemplate = true))
                    }
                }
                is TemplateNode.Loop -> {
                    context.closeImplicitBlocks()
                    val records = resolveRecords(node.key, state, context)
                    val count = records.size
                    for ((index, record) in records.withIndex()) {
                        val itemState = buildItemState(state, record, node.alias, index, count)
                        expandNodes(node.body, itemState, context)
                        context.closeImplicitBlocks()
                    }
                }
            }
            i++
        }
    }

    private fun parseTemplate(lines: List<String>): List<TemplateNode> {
        var index = 0
        return parseTemplateNodes(lines, getIndex = { index }, setIndex = { index = it })
    }

    private fun parseTemplateNodes(
        lines: List<String>,
        getIndex: () -> Int,
        setIndex: (Int) -> Unit
    ): List<TemplateNode> {
        val nodes = mutableListOf<TemplateNode>()
        while (getIndex() < lines.size) {
            val line = lines[getIndex()]
            val trimmed = line.trim()

            if (trimmed == "~~~") {
                return nodes
            }

            if (trimmed.startsWith("~~~") && trimmed.length > 3) {
                val rest = trimmed.substring(3).trim()
                if (rest.isNotEmpty()) {
                    val aliasParts = rest.split(Regex("""\s+as\s+""", RegexOption.IGNORE_CASE))
                    val key = aliasParts[0].trim()
                    val alias = if (aliasParts.size > 1) aliasParts[1].trim() else null
                    if (key.isNotEmpty()) {
                        setIndex(getIndex() + 1)
                        val body = parseTemplateNodes(lines, getIndex, setIndex)
                        if (getIndex() < lines.size) {
                            setIndex(getIndex() + 1)
                        }
                        nodes.add(TemplateNode.Loop(key, alias, body))
                        continue
                    }
                }
            }

            nodes.add(TemplateNode.Line(line))
            setIndex(getIndex() + 1)
        }
        return nodes
    }

    private fun isLoopScopedExpression(expr: String, state: Map<String, MarkdownVariable>): Boolean {
        val ast = MarkdownRuleExprParser.parse(expr)
        val fields = ast.referencedFields()
        if (fields.isEmpty()) return false
        return fields.any { field ->
            val clean = field.removePrefix("$").removePrefix("@")
            field in loopBuiltins || clean in loopBuiltins || state.containsKey(field) || state.containsKey(clean) || state.keys.any { it.startsWith(clean) }
        }
    }
}
