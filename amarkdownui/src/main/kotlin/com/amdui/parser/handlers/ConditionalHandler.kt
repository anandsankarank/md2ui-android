package com.amdui.parser.handlers

import com.amdui.entity.MarkdownTag
import com.amdui.parser.MarkdownFinalizableHandler
import com.amdui.parser.MarkdownLineHandler
import com.amdui.parser.MarkdownParserContext
import com.amdui.parser.MarkdownResettableHandler
import java.util.ArrayDeque

/**
 * Line handler for ||| conditional and multi-state switch fences. Priority: 8.
 */
class ConditionalHandler : MarkdownLineHandler, MarkdownFinalizableHandler, MarkdownResettableHandler {
    override val priority: Int = 6

    private sealed class ConditionalPhase {
        object TrueView : ConditionalPhase()
        object FalseView : ConditionalPhase()
        data class CaseHeader(
            val value: String,
            val delay: Double? = null,
            val target: String? = null,
            val announcement: String? = null
        ) : ConditionalPhase()
        data class CaseBody(
            val value: String,
            val delay: Double? = null,
            val target: String? = null,
            val announcement: String? = null
        ) : ConditionalPhase()
        object DefaultBody : ConditionalPhase()
    }

    private data class ActiveConditional(
        val condition: String,
        val isSwitch: Boolean,
        var phase: ConditionalPhase
    )

    private val condStack = ArrayDeque<ActiveConditional>()

    override fun reset() {
        condStack.clear()
    }

    override fun finalize(context: MarkdownParserContext) {
        while (condStack.isNotEmpty()) {
            closeCurrentItem(condStack.pop(), context)
        }
    }

    override fun claims(line: String, context: MarkdownParserContext): Boolean {
        val trimmed = line.trim()
        if (trimmed == "|||") {
            return condStack.isNotEmpty()
        }
        if (trimmed.startsWith("|||") && trimmed.length > 3) {
            val expr = trimmed.substring(3).trim()
            return expr.isNotEmpty()
        }

        if (condStack.isNotEmpty()) {
            val item = condStack.peek() ?: return false
            if (!item.isSwitch) {
                return item.phase is ConditionalPhase.TrueView && trimmed.startsWith("else:")
            } else {
                val lower = trimmed.lowercase()
                if (lower.startsWith("case ")) return true
                if (trimmed == "default:" || trimmed == "default") return true

                val phase = item.phase
                if (phase is ConditionalPhase.CaseHeader) {
                    if (isHeaderAttribute(trimmed)) {
                        return true
                    } else {
                        // First non-attribute line ends the header: open the case body now so
                        // subsequent handlers place this block inside the active case!
                        openCaseBody(item, phase, context)
                        return false
                    }
                }
            }
        }
        return false
    }

    private fun isHeaderAttribute(trimmed: String): Boolean {
        val lower = trimmed.lowercase()
        return lower.startsWith("after:") ||
               lower.startsWith("transition:") ||
               lower.startsWith("announce:") ||
               lower.startsWith("accessibility:") ||
               trimmed == "---"
    }

    private fun openCaseBody(item: ActiveConditional, header: ConditionalPhase.CaseHeader, context: MarkdownParserContext) {
        context.closeImplicitBlocks()
        val tag = MarkdownTag.ConditionalCase(
            value = header.value,
            transitionDelay = header.delay,
            transitionTarget = header.target,
            announcement = header.announcement
        )
        context.startElement(tag)
        item.phase = ConditionalPhase.CaseBody(header.value, header.delay, header.target, header.announcement)
    }

    override fun handle(line: String, context: MarkdownParserContext) {
        val trimmed = line.trim()

        if (trimmed == "|||") {
            if (condStack.isNotEmpty()) {
                closeCurrentItem(condStack.pop(), context)
            }
            return
        }

        if (trimmed.startsWith("|||") && trimmed.length > 3) {
            val expr = trimmed.substring(3).trim()
            val lowerExpr = expr.lowercase()

            if ((lowerExpr == "else" || lowerExpr == "else:") && condStack.isNotEmpty()) {
                val top = condStack.peek()
                if (top != null && !top.isSwitch && top.phase is ConditionalPhase.TrueView) {
                    context.closeImplicitBlocks()
                    context.startElement(MarkdownTag.ConditionalElse)
                    top.phase = ConditionalPhase.FalseView
                    return
                }
            }

            if (lowerExpr.startsWith("else if ") || lowerExpr.startsWith("elif ")) {
                val prefixLen = if (lowerExpr.startsWith("else if ")) 8 else 5
                val stripped = expr.substring(prefixLen).trim()
                val top = condStack.peek()
                if (top != null && !top.isSwitch) {
                    closeCurrentItem(condStack.pop(), context)
                }
                if (stripped.isNotEmpty()) {
                    handleOpen(stripped, context)
                }
                return
            }

            val top = condStack.peek()
            if (top != null && !top.isSwitch && top.phase is ConditionalPhase.TrueView &&
                isSameVariableEqualityChain(top.condition, expr)
            ) {
                closeCurrentItem(condStack.pop(), context)
            }

            handleOpen(expr, context)
            return
        }

        if (condStack.isNotEmpty()) {
            val item = condStack.peek() ?: return
            if (!item.isSwitch) {
                if (item.phase is ConditionalPhase.TrueView && (trimmed.startsWith("else:") || trimmed == "else")) {
                    context.closeImplicitBlocks()
                    context.startElement(MarkdownTag.ConditionalElse)
                    item.phase = ConditionalPhase.FalseView
                }
            } else {
                handleSwitchInFence(trimmed, item, context)
            }
        }
    }

    private fun isSameVariableEqualityChain(prevExpr: String, nextExpr: String): Boolean {
        if (prevExpr.contains("{{") || nextExpr.contains("{{")) return false
        val v1 = extractEqualityVariable(prevExpr) ?: return false
        val v2 = extractEqualityVariable(nextExpr) ?: return false
        return v1 == v2
    }

    private fun extractEqualityVariable(expr: String): String? {
        val eqIdx = expr.indexOf("==")
        if (eqIdx < 0) return null
        var lhs = expr.substring(0, eqIdx).trim()
        if (lhs.startsWith("@")) lhs = lhs.drop(1).trim()
        if (lhs.isEmpty() || !lhs.all { it.isLetterOrDigit() || it == '_' || it == '.' }) return null
        return lhs
    }

    private fun handleOpen(expr: String, context: MarkdownParserContext) {
        context.closeImplicitBlocks()
        val isSwitch = expr.lowercase().startsWith("switch ")
        val tag = MarkdownTag.Conditional(expr)
        context.startElement(tag)

        if (isSwitch) {
            condStack.push(ActiveConditional(
                condition = expr,
                isSwitch = true,
                phase = ConditionalPhase.CaseHeader(value = "")
            ))
        } else {
            condStack.push(ActiveConditional(
                condition = expr,
                isSwitch = false,
                phase = ConditionalPhase.TrueView
            ))
        }
    }

    private fun handleSwitchInFence(trimmed: String, item: ActiveConditional, context: MarkdownParserContext) {
        val lower = trimmed.lowercase()

        // Check for `case <value>:`
        if (lower.startsWith("case ")) {
            closeActiveSwitchBranch(item, context)

            var raw = trimmed.substring(5).trim()
            if (raw.endsWith(":")) raw = raw.dropLast(1).trim()

            var caseVal = raw
            var inlineDelay: Double? = null
            var inlineTarget: String? = null
            var inlineAnnounce: String? = null

            if (raw.contains('[') && raw.contains(']') && raw.indexOf('[') < raw.indexOf(']')) {
                val openB = raw.indexOf('[')
                val closeB = raw.indexOf(']')
                caseVal = raw.substring(0, openB).trim()
                val inside = raw.substring(openB + 1, closeB).trim()
                val trans = extractTransition(inside)
                inlineDelay = trans.delay
                inlineTarget = trans.target
                inlineAnnounce = trans.announcement
            }

            item.phase = ConditionalPhase.CaseHeader(
                value = caseVal,
                delay = inlineDelay,
                target = inlineTarget,
                announcement = inlineAnnounce
            )
            return
        }

        // Check for `default:` or `default`
        if (trimmed == "default:" || trimmed == "default") {
            closeActiveSwitchBranch(item, context)
            context.closeImplicitBlocks()
            context.startElement(MarkdownTag.ConditionalDefault)
            item.phase = ConditionalPhase.DefaultBody
            return
        }

        // Attributes in CaseHeader
        val phase = item.phase
        if (phase is ConditionalPhase.CaseHeader) {
            if (lower.startsWith("after:") || lower.startsWith("transition:")) {
                val trans = extractTransition(trimmed)
                val delay = trans.delay ?: phase.delay
                val target = trans.target ?: phase.target
                val announce = trans.announcement ?: phase.announcement
                item.phase = phase.copy(delay = delay, target = target, announcement = announce)
                return
            }

            if (lower.startsWith("announce:") || lower.startsWith("accessibility:")) {
                val colonIdx = trimmed.indexOf(':')
                val text = trimmed.substring(colonIdx + 1).trim().trim('"', '\'')
                item.phase = phase.copy(announcement = text)
                return
            }

            if (trimmed == "---") {
                openCaseBody(item, phase, context)
                return
            }
        }
    }

    private fun closeActiveSwitchBranch(item: ActiveConditional, context: MarkdownParserContext) {
        when (val phase = item.phase) {
            is ConditionalPhase.CaseBody -> {
                context.closeImplicitBlocks()
                context.endElement(MarkdownTag.ConditionalCase(
                    value = phase.value,
                    transitionDelay = phase.delay,
                    transitionTarget = phase.target,
                    announcement = phase.announcement
                ))
            }
            is ConditionalPhase.CaseHeader -> {
                if (phase.value.isNotEmpty()) {
                    context.closeImplicitBlocks()
                    val tag = MarkdownTag.ConditionalCase(
                        value = phase.value,
                        transitionDelay = phase.delay,
                        transitionTarget = phase.target,
                        announcement = phase.announcement
                    )
                    context.startElement(tag)
                    context.endElement(tag)
                }
            }
            is ConditionalPhase.DefaultBody -> {
                context.closeImplicitBlocks()
                context.endElement(MarkdownTag.ConditionalDefault)
            }
            else -> {}
        }
    }

    private fun closeCurrentItem(item: ActiveConditional, context: MarkdownParserContext) {
        if (item.isSwitch) {
            closeActiveSwitchBranch(item, context)
        }
        context.closeImplicitBlocks()
        context.endElement(MarkdownTag.Conditional(item.condition))
    }

    private fun extractTransition(text: String): TransitionInfo {
        var delay: Double? = null
        var target: String? = null
        var announcement: String? = null

        val items = text.split(',').map { it.trim() }
        for (part in items) {
            val lower = part.lowercase()
            if (lower.startsWith("announce:") || lower.startsWith("accessibility:")) {
                val colonIdx = part.indexOf(':')
                announcement = part.substring(colonIdx + 1).trim().trim('"', '\'')
            } else {
                var cleaned = part
                if (cleaned.contains(':')) {
                    cleaned = cleaned.substringAfter(':').trim()
                }
                val splitArrow = cleaned.split("->").map { it.trim() }
                if (splitArrow.size == 2) {
                    delay = parseDelay(splitArrow[0])
                    val t = splitArrow[1]
                    target = t.ifEmpty { null }
                }
            }
        }
        return TransitionInfo(delay, target, announcement)
    }

    private data class TransitionInfo(
        val delay: Double?,
        val target: String?,
        val announcement: String?
    )

    private fun parseDelay(string: String): Double? {
        val lower = string.lowercase().trim()
        return if (lower.endsWith("ms")) {
            lower.dropLast(2).trim().toDoubleOrNull()?.let { it / 1000.0 }
        } else if (lower.endsWith("s")) {
            lower.dropLast(1).trim().toDoubleOrNull()
        } else {
            lower.toDoubleOrNull()
        }
    }
}
