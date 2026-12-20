package com.amdui.ui

import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownVariable
import com.amdui.style.LocalMarkdownTheme
import com.amdui.style.MarkdownTheme

/**
 * Rich text composable with inline markdown parsing and {{key}} interpolation (ADR 009).
 */
@Composable
fun MarkdownTextView(
    text: String,
    modifier: Modifier = Modifier,
    variables: Map<String, MarkdownVariable> = emptyMap(),
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: androidx.compose.ui.text.style.TextAlign? = null,
    style: TextStyle = LocalTextStyle.current
) {
    val theme = LocalMarkdownTheme.current
    var tick by remember { mutableStateOf(0L) }
    val hasInterpolation = remember(text) { text.contains("{{") }
    val needsLiveTicker = remember(text) {
        hasInterpolation && (text.contains("countdown", ignoreCase = true) || text.contains("relative", ignoreCase = true))
    }
    if (needsLiveTicker) {
        LaunchedEffect(text) {
            while (true) {
                delay(1000L)
                tick++
            }
        }
    }
    val interpolated = if (hasInterpolation) {
        remember(text, variables, tick, theme) {
            sanitizePlatformSymbols(resolveInterpolation(text, variables, theme = theme))
        }
    } else {
        remember(text) {
            sanitizePlatformSymbols(text)
        }
    }
    val annotated = remember(interpolated, theme) {
        parseInlineMarkdown(interpolated, theme.colors.primary, theme.colors.codeBackground, theme.colors.codeText, theme = theme)
    }

    val onFootnoteClick = LocalOnFootnoteClick.current
    val onAction = LocalOnAction.current
    val uriHandler = LocalUriHandler.current

    val hasClickable = annotated.getStringAnnotations("FOOTNOTE", 0, annotated.length).isNotEmpty() ||
            annotated.getStringAnnotations("URL", 0, annotated.length).isNotEmpty()

    if (hasClickable) {
        ClickableText(
            text = annotated,
            modifier = modifier,
            style = style.copy(
                color = if (color != Color.Unspecified) color else theme.colors.onSurface,
                fontSize = if (fontSize != TextUnit.Unspecified) fontSize else style.fontSize,
                fontWeight = fontWeight ?: style.fontWeight,
                textAlign = textAlign ?: style.textAlign ?: androidx.compose.ui.text.style.TextAlign.Start
            ),
            onClick = { offset ->
                annotated.getStringAnnotations("FOOTNOTE", offset, offset).firstOrNull()?.let { ann ->
                    onFootnoteClick?.invoke(ann.item)
                }
                annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.let { ann ->
                    val url = ann.item
                    if (url.startsWith("action:")) {
                        val trigger = url.removePrefix("action:")
                        val triggerObj = MarkdownAction.Trigger.parse(trigger)
                        onAction?.invoke(MarkdownAction(id = "link_action", label = "", trigger = triggerObj))
                    } else {
                        try {
                            uriHandler.openUri(url)
                        } catch (_: Exception) {}
                    }
                }
            }
        )
    } else {
        Text(
            text = annotated,
            modifier = modifier,
            color = if (color != Color.Unspecified) color else theme.colors.onSurface,
            fontSize = fontSize,
            fontWeight = fontWeight,
            textAlign = textAlign,
            style = style
        )
    }
}

private val APPLE_PAY_DUP_REGEX = Regex("""[\uF8FF]\s*Pay\s+Apple\s+Pay""", RegexOption.IGNORE_CASE)
private val APPLE_PAY_REGEX = Regex("""[\uF8FF]\s*Pay""", RegexOption.IGNORE_CASE)
private val INTERPOLATION_REGEX = Regex("""\{\{([^}]+)\}(?:\{([^}]+)\}\}?|\}(?:\{([^}]+)\}(?!.*?\{\}))?)""")
private val DATE_LIKE_REGEX = Regex("""^\d{4}[-/]\d{2}[-/]\d{2}""")

fun sanitizePlatformSymbols(text: String): String {
    if (!text.contains('\uF8FF') && !text.contains('')) return text
    return text
        .replace(APPLE_PAY_DUP_REGEX, "Apple Pay")
        .replace(APPLE_PAY_REGEX, "Apple Pay")
        .replace("\uF8FF", "")
        .replace("", "")
}

fun isKnownInterpolationFormat(str: String): Boolean {
    val lower = str.trim().lowercase()
    val known = setOf(
        "currency", "number", "decimal", "percent", "phone",
        "date", "date-short", "date-long", "date-time",
        "uppercase", "lowercase", "capitalize",
        "list", "display", "text",
        "relativetime", "relative", "countdown"
    )
    if (known.contains(lower)) return true
    if (lower.startsWith("currency:")) return true
    if (lower.startsWith("date:")) return true
    if (str.contains('#')) return true
    return false
}

fun parseInterpolationSegments(segments: List<String>): Triple<String, String?, String?> {
    val key = segments[0].trim()
    if (segments.size == 2) {
        val seg1 = segments[1].trim()
        return if (isKnownInterpolationFormat(seg1)) {
            Triple(key, null, seg1)
        } else {
            Triple(key, seg1.ifEmpty { null }, null)
        }
    }
    val fallback = if (segments.size >= 2) segments[1].trim().ifEmpty { null } else null
    val format = if (segments.size >= 3) segments[2].trim().ifEmpty { null } else null
    return Triple(key, fallback, format)
}

private val countdownAnchors = java.util.concurrent.ConcurrentHashMap<String, Long>()

fun resetCountdownAnchors() {
    countdownAnchors.clear()
}

fun applyFormat(
    format: String,
    value: String,
    numVal: Double?,
    variable: MarkdownVariable?,
    referenceTimestampMs: Long? = null
): String {
    val fmt = format.trim().lowercase()
    return when {
        fmt.startsWith("currency") -> {
            val symbol = if (format.contains(':')) format.substringAfter(':').trim() else "$"
            val n = numVal ?: (if (variable is MarkdownVariable.NumberVal) variable.value else value.toDoubleOrNull())
            if (n != null) {
                val symbols = java.text.DecimalFormatSymbols(java.util.Locale.US)
                val df = java.text.DecimalFormat("#,##0.00", symbols)
                "$symbol${df.format(n)}"
            } else {
                value
            }
        }
        fmt == "phone" -> {
            applyMaskPattern("(###) ###-####", value)
        }
        fmt == "number" || fmt == "decimal" -> {
            val n = numVal ?: (if (variable is MarkdownVariable.NumberVal) variable.value else value.toDoubleOrNull())
            if (n != null) {
                val symbols = java.text.DecimalFormatSymbols(java.util.Locale.US)
                if (n % 1.0 == 0.0) java.text.DecimalFormat("#,##0", symbols).format(n)
                else java.text.DecimalFormat("#,##0.##", symbols).format(n)
            } else {
                value
            }
        }
        fmt == "percent" -> {
            val n = numVal ?: (if (variable is MarkdownVariable.NumberVal) variable.value else value.toDoubleOrNull())
            if (n != null) {
                val pct = if (kotlin.math.abs(n) > 1.0) n else n * 100.0
                if (pct % 1.0 == 0.0) "${pct.toLong()}%" else String.format(java.util.Locale.US, "%.1f%%", pct)
            } else {
                value
            }
        }
        fmt == "uppercase" -> value.uppercase()
        fmt == "lowercase" -> value.lowercase()
        fmt == "capitalize" -> value.replaceFirstChar { if (it.isLowerCase()) it.titlecase(java.util.Locale.US) else it.toString() }
        fmt == "list" -> {
            if (variable is MarkdownVariable.ArrayVal) {
                variable.items.joinToString(", ") { it.asString() }
            } else {
                value
            }
        }
        fmt.startsWith("date") -> {
            val pattern = when {
                fmt == "date-short" -> "M/d/yy"
                fmt == "date-long" -> "MMMM d, yyyy"
                fmt == "date-time" -> "MMM d, yyyy, h:mm a"
                format.contains(':') -> format.substringAfter(':').trim()
                else -> "yyyy-MM-dd"
            }
            val ts: Long? = when (variable) {
                is MarkdownVariable.DateVal -> variable.timestampMs
                is MarkdownVariable.NumberVal -> variable.value.toLong()
                else -> {
                    MarkdownVariable.parseDate(value)?.time ?: value.toLongOrNull()
                }
            }
            if (ts != null) {
                val sdf = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getDefault()
                }
                sdf.format(java.util.Date(ts))
            } else {
                value
            }
        }
        fmt == "relativetime" || fmt == "relative" -> {
            val now = referenceTimestampMs ?: System.currentTimeMillis()
            val ts: Long? = when (variable) {
                is MarkdownVariable.DateVal -> variable.timestampMs
                is MarkdownVariable.NumberVal -> {
                    val n = variable.value
                    if (n > 1_000_000_000_000.0) n.toLong()
                    else if (n > 1_000_000_000.0) (n * 1000).toLong()
                    else now + (n * 1000).toLong()
                }
                else -> {
                    MarkdownVariable.parseDate(value)?.time ?: value.toDoubleOrNull()?.let { n ->
                        if (n > 1_000_000_000_000.0) n.toLong()
                        else if (n > 1_000_000_000.0) (n * 1000).toLong()
                        else now + (n * 1000).toLong()
                    }
                }
            }
            if (ts != null) {
                val diffMs = now - ts
                val diffSec = diffMs / 1000
                val absSec = kotlin.math.abs(diffSec)
                when {
                    absSec < 5 -> "just now"
                    diffSec < 0 -> when {
                        absSec < 60 -> "in ${absSec}s"
                        absSec < 3600 -> "in ${absSec / 60}m"
                        absSec < 86400 -> "in ${absSec / 3600}h"
                        else -> "in ${absSec / 86400}d"
                    }
                    diffSec < 60 -> "${diffSec}s ago"
                    diffSec < 3600 -> "${diffSec / 60}m ago"
                    diffSec < 86400 -> "${diffSec / 3600}h ago"
                    else -> "${diffSec / 86400}d ago"
                }
            } else {
                value
            }
        }
        fmt == "countdown" -> {
            val now = System.currentTimeMillis()
            val targetTs: Long? = when (variable) {
                is MarkdownVariable.DateVal -> variable.timestampMs
                is MarkdownVariable.NumberVal -> {
                    val n = variable.value
                    if (n > 1_000_000_000_000.0) n.toLong()
                    else if (n > 1_000_000_000.0) (n * 1000).toLong()
                    else {
                        val anchor = referenceTimestampMs ?: countdownAnchors.getOrPut("num_${n}") { now }
                        anchor + (n * 1000).toLong()
                    }
                }
                else -> {
                    MarkdownVariable.parseDate(value)?.time ?: value.toDoubleOrNull()?.let { n ->
                        if (n > 1_000_000_000_000.0) n.toLong()
                        else if (n > 1_000_000_000.0) (n * 1000).toLong()
                        else {
                            val anchor = referenceTimestampMs ?: countdownAnchors.getOrPut("str_${value}") { now }
                            anchor + (n * 1000).toLong()
                        }
                    }
                }
            }
            if (targetTs != null) {
                val diffMs = targetTs - now
                if (diffMs <= 0) {
                    "00:00"
                } else {
                    val totalSec = diffMs / 1000
                    val hours = totalSec / 3600
                    val minutes = (totalSec % 3600) / 60
                    val seconds = totalSec % 60
                    if (hours > 0) {
                        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
                    } else {
                        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
                    }
                }
            } else {
                value
            }
        }
        fmt.contains('#') -> {
            applyMaskPattern(format, value)
        }
        else -> value
    }
}

private fun applyMaskPattern(mask: String, value: String): String {
    val digits = value.filter { it.isDigit() }
    val sb = StringBuilder()
    var digitIndex = 0
    for (ch in mask) {
        if (ch == '#') {
            if (digitIndex < digits.length) {
                sb.append(digits[digitIndex])
                digitIndex++
            } else {
                break
            }
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * Replaces `{{key}}` and `{{obj.field}}` with runtime variable values.
 */
fun resolveInterpolation(
    raw: String,
    variables: Map<String, MarkdownVariable>,
    forTemplate: Boolean = false,
    theme: MarkdownTheme = MarkdownTheme()
): String {
    if (!raw.contains("{{")) return raw

    // Match `{{ expr }}`, `{{ expr }{styleSpec}}`, `{{ expr }{styleSpec}`, or `{{ expr }}{styleSpec}` (when not followed by `{}`)
    return INTERPOLATION_REGEX.replace(raw) { matchResult ->
        val inside = matchResult.groupValues[1].trim()
        val inlineStyleSpec = matchResult.groupValues[2].trim().ifEmpty { matchResult.groupValues[3].trim() }
        val parts = inside.split('|')
        val (key, fallback, format) = parseInterpolationSegments(parts)
        var variable = variables[key] ?: variables.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value

        // Resolve path subscript like tasks[task-1].isCompleted
        if (variable == null && key.contains('[') && key.contains(']')) {
            variable = com.amdui.parser.MarkdownArrayActionEngine.resolvePath(key, variables)
        }

        // Resolve .completedCount / .pendingCount / .count / .length on key if not directly found
        if (variable == null) {
            val lower = key.lowercase()
            if (lower.endsWith(".completedcount")) {
                val targetKey = key.dropLast(15)
                val target = variables[targetKey] ?: variables.entries.firstOrNull { it.key.equals(targetKey, ignoreCase = true) }?.value
                if (target is MarkdownVariable.ArrayVal) {
                    val c = target.items.count { item ->
                        if (item is MarkdownVariable.ObjectVal) {
                            val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                            return@count v?.asBoolean() == true
                        }
                        false
                    }
                    variable = MarkdownVariable.NumberVal(c.toDouble())
                }
            } else if (lower.endsWith(".pendingcount")) {
                val targetKey = key.dropLast(13)
                val target = variables[targetKey] ?: variables.entries.firstOrNull { it.key.equals(targetKey, ignoreCase = true) }?.value
                if (target is MarkdownVariable.ArrayVal) {
                    val c = target.items.count { item ->
                        if (item is MarkdownVariable.ObjectVal) {
                            val v = item.properties["isCompleted"] ?: item.properties["completed"] ?: item.properties["done"] ?: item.properties["isDone"]
                            return@count v?.asBoolean() == false
                        }
                        false
                    }
                    variable = MarkdownVariable.NumberVal(c.toDouble())
                }
            } else if (lower.endsWith(".count") || lower.endsWith(".length")) {
                val targetKey = key.substringBeforeLast('.')
                val target = variables[targetKey] ?: variables.entries.firstOrNull { it.key.equals(targetKey, ignoreCase = true) }?.value
                val count = when (target) {
                    is MarkdownVariable.ArrayVal -> target.items.size
                    is MarkdownVariable.ObjectVal -> target.properties.size
                    is MarkdownVariable.StringVal -> target.value.length
                    else -> null
                }
                if (count != null) {
                    variable = MarkdownVariable.NumberVal(count.toDouble())
                }
            }
        }

        // Dynamic arithmetic or expression evaluation
        var numResult: Double? = null
        var strResult: String? = null
        val rawVal = variable?.asString()
        val isDateLike = variable is MarkdownVariable.DateVal ||
            (rawVal != null && DATE_LIKE_REGEX.containsMatchIn(rawVal.trim()))
        val exprToEval = when {
            !isDateLike && rawVal != null && com.amdui.parser.MarkdownArithmeticEvaluator.hasArithmeticOperators(rawVal) -> rawVal
            com.amdui.parser.MarkdownArithmeticEvaluator.hasArithmeticOperators(key) -> key
            else -> null
        }

        if (exprToEval != null) {
            val evalNum = com.amdui.parser.MarkdownArithmeticEvaluator.evaluate(exprToEval, variables)
            if (evalNum != null) {
                numResult = evalNum
                variable = MarkdownVariable.NumberVal(evalNum)
            } else {
                val evalStr = com.amdui.parser.MarkdownArithmeticEvaluator.evaluateString(exprToEval, variables)
                if (evalStr != null) {
                    strResult = evalStr
                    variable = MarkdownVariable.StringVal(evalStr)
                }
            }
        }

        val rawResolved = if (forTemplate) {
            variable?.interpolationValue()
        } else {
            strResult ?: variable?.asString()
        }

        var finalValue = rawResolved ?: fallback ?: (if (format != null) null else matchResult.value)
        if (finalValue != null && format != null) {
            finalValue = applyFormat(format, finalValue, numResult ?: variable?.asNumber(), variable)
        }

        val resolvedText = finalValue ?: matchResult.value
        if (!forTemplate && inlineStyleSpec.isNotEmpty() && parseStyleSpec(inlineStyleSpec, theme) != null) {
            "{$inlineStyleSpec}$resolvedText{}"
        } else if (forTemplate && inlineStyleSpec.isNotEmpty() && matchResult.groupValues[3].isNotEmpty()) {
            "$resolvedText{$inlineStyleSpec}"
        } else {
            resolvedText
        }
    }
}

/**
 * Parses bold, italic, bold+italic, inline code, links, strikethrough, underline,
 * superscript, subscript, and custom color styles into an [AnnotatedString].
 */
fun parseInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
    theme: MarkdownTheme = MarkdownTheme()
): AnnotatedString {
    return buildAnnotatedString {
        appendInlineMarkdown(text, linkColor, codeBgColor, codeTextColor, theme)
    }
}

private fun AnnotatedString.Builder.appendInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBgColor: Color,
    codeTextColor: Color,
    theme: MarkdownTheme = MarkdownTheme()
) {
    var cursor = 0
    val len = text.length

    val openTokens = mutableListOf<String>()
    val boldStarts = mutableListOf<Int>()
    val italicStarts = mutableListOf<Int>()
    val strikeStarts = mutableListOf<Int>()
    val underlineStarts = mutableListOf<Int>()
    val superStarts = mutableListOf<Int>()
    val subStarts = mutableListOf<Int>()
    val customStyleStarts = mutableListOf<Pair<Int, SpanStyle>>()

    while (cursor < len) {
        val remainder = text.substring(cursor)

        // 1. Inline code: `code` or ``code``
        if (text[cursor] == '`') {
            var openCount = 0
            while (cursor + openCount < len && text[cursor + openCount] == '`') {
                openCount++
            }
            var search = cursor + openCount
            var foundClose = -1
            while (search < len) {
                if (text[search] == '`') {
                    var closeCount = 0
                    while (search + closeCount < len && text[search + closeCount] == '`') {
                        closeCount++
                    }
                    if (closeCount == openCount) {
                        foundClose = search
                        break
                    }
                    search += closeCount
                } else {
                    search++
                }
            }
            if (foundClose != -1) {
                val codeText = text.substring(cursor + openCount, foundClose)
                val start = length
                append(codeText)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                        color = codeTextColor
                    ),
                    start,
                    length
                )
                cursor = foundClose + openCount
                continue
            }
        }

        // 1.5. Footnotes: [^id]
        if (remainder.startsWith("[^")) {
            val closeBracket = text.indexOf(']', cursor + 2)
            if (closeBracket != -1) {
                val fnId = text.substring(cursor + 2, closeBracket)
                val start = length
                append("[$fnId]")
                addStyle(
                    SpanStyle(
                        baselineShift = BaselineShift.Superscript,
                        fontSize = 11.sp,
                        color = linkColor,
                        fontWeight = FontWeight.SemiBold
                    ),
                    start,
                    length
                )
                addStringAnnotation(tag = "FOOTNOTE", annotation = fnId, start = start, end = length)
                cursor = closeBracket + 1
                continue
            }
        }

        // 2. Links: [label](url)
        if (text[cursor] == '[') {
            val closeBracket = text.indexOf(']', cursor + 1)
            if (closeBracket != -1 && closeBracket + 1 < len && text[closeBracket + 1] == '(') {
                val closeParen = text.indexOf(')', closeBracket + 2)
                if (closeParen != -1) {
                    val label = text.substring(cursor + 1, closeBracket)
                    val url = text.substring(closeBracket + 2, closeParen)
                    val start = length
                    appendInlineMarkdown(label, linkColor, codeBgColor, codeTextColor)
                    val end = length
                    addStyle(
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline
                        ),
                        start,
                        end
                    )
                    addStringAnnotation(tag = "URL", annotation = url, start = start, end = end)
                    cursor = closeParen + 1
                    continue
                }
            }
        }

        // 3. Strikethrough: ~~text~~
        if (remainder.startsWith("~~")) {
            val isOpen = openTokens.contains("~~")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (strikeStarts.isNotEmpty()) {
                    val start = strikeStarts.removeAt(strikeStarts.size - 1)
                    addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
                }
                openTokens.remove("~~")
                cursor += 2
                continue
            } else if (!isOpen && cursor + 2 < len && !text[cursor + 2].isWhitespace() && hasCloser(text, cursor + 2, "~~")) {
                strikeStarts.add(length)
                openTokens.add("~~")
                cursor += 2
                continue
            }
        }

        // 4. Underline: ++text++
        if (remainder.startsWith("++")) {
            val isOpen = openTokens.contains("++")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (underlineStarts.isNotEmpty()) {
                    val start = underlineStarts.removeAt(underlineStarts.size - 1)
                    addStyle(SpanStyle(textDecoration = TextDecoration.Underline), start, length)
                }
                openTokens.remove("++")
                cursor += 2
                continue
            } else if (!isOpen && cursor + 2 < len && !text[cursor + 2].isWhitespace() && hasCloser(text, cursor + 2, "++")) {
                underlineStarts.add(length)
                openTokens.add("++")
                cursor += 2
                continue
            }
        }

        // 5. Asterisk variants: ***, **, *
        if (remainder.startsWith("***")) {
            val boldOpen = openTokens.contains("**")
            val italicOpen = openTokens.contains("*")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (boldOpen && italicOpen && canClose) {
                if (italicStarts.isNotEmpty()) {
                    val startItalic = italicStarts.removeAt(italicStarts.size - 1)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startItalic, length)
                }
                if (boldStarts.isNotEmpty()) {
                    val startBold = boldStarts.removeAt(boldStarts.size - 1)
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startBold, length)
                }
                openTokens.remove("*")
                openTokens.remove("**")
                cursor += 3
                continue
            } else if (!boldOpen && !italicOpen && cursor + 3 < len && !text[cursor + 3].isWhitespace() && hasCloser(text, cursor + 3, "***")) {
                italicStarts.add(length)
                boldStarts.add(length)
                openTokens.add("*")
                openTokens.add("**")
                cursor += 3
                continue
            }
        }

        if (remainder.startsWith("**") && !remainder.startsWith("***")) {
            val isOpen = openTokens.contains("**")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (boldStarts.isNotEmpty()) {
                    val startBold = boldStarts.removeAt(boldStarts.size - 1)
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startBold, length)
                }
                openTokens.remove("**")
                cursor += 2
                continue
            } else if (!isOpen && cursor + 2 < len && !text[cursor + 2].isWhitespace() && hasCloser(text, cursor + 2, "**")) {
                boldStarts.add(length)
                openTokens.add("**")
                cursor += 2
                continue
            }
        }

        if (remainder.startsWith("*") && !remainder.startsWith("**")) {
            val isOpen = openTokens.contains("*")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (italicStarts.isNotEmpty()) {
                    val startItalic = italicStarts.removeAt(italicStarts.size - 1)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startItalic, length)
                }
                openTokens.remove("*")
                cursor += 1
                continue
            } else if (!isOpen && cursor + 1 < len && !text[cursor + 1].isWhitespace() && hasCloser(text, cursor + 1, "*")) {
                italicStarts.add(length)
                openTokens.add("*")
                cursor += 1
                continue
            }
        }

        // 6. Underscore variants: ___, __, _ (with flanking rules to protect snake_case)
        if (remainder.startsWith("___")) {
            val canOpen = !isWordCharBefore(text, cursor) && !isWhitespaceAfter(text, cursor, 3)
            val canClose = !isWordCharAfter(text, cursor, 3) && (cursor > 0 && !text[cursor - 1].isWhitespace())
            val boldOpen = openTokens.contains("__")
            val italicOpen = openTokens.contains("_")
            if (boldOpen && italicOpen && canClose) {
                if (italicStarts.isNotEmpty()) {
                    val startItalic = italicStarts.removeAt(italicStarts.size - 1)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startItalic, length)
                }
                if (boldStarts.isNotEmpty()) {
                    val startBold = boldStarts.removeAt(boldStarts.size - 1)
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startBold, length)
                }
                openTokens.remove("_")
                openTokens.remove("__")
                cursor += 3
                continue
            } else if (!boldOpen && !italicOpen && canOpen && hasCloser(text, cursor + 3, "___")) {
                italicStarts.add(length)
                boldStarts.add(length)
                openTokens.add("_")
                openTokens.add("__")
                cursor += 3
                continue
            }
        }

        if (remainder.startsWith("__") && !remainder.startsWith("___")) {
            val canOpen = !isWordCharBefore(text, cursor) && !isWhitespaceAfter(text, cursor, 2)
            val canClose = !isWordCharAfter(text, cursor, 2) && (cursor > 0 && !text[cursor - 1].isWhitespace())
            val isOpen = openTokens.contains("__")
            if (isOpen && canClose) {
                if (boldStarts.isNotEmpty()) {
                    val startBold = boldStarts.removeAt(boldStarts.size - 1)
                    addStyle(SpanStyle(fontWeight = FontWeight.Bold), startBold, length)
                }
                openTokens.remove("__")
                cursor += 2
                continue
            } else if (!isOpen && canOpen && hasCloser(text, cursor + 2, "__")) {
                boldStarts.add(length)
                openTokens.add("__")
                cursor += 2
                continue
            }
        }

        if (remainder.startsWith("_") && !remainder.startsWith("__")) {
            val canOpen = !isWordCharBefore(text, cursor) && !isWhitespaceAfter(text, cursor, 1)
            val canClose = !isWordCharAfter(text, cursor, 1) && (cursor > 0 && !text[cursor - 1].isWhitespace())
            val isOpen = openTokens.contains("_")
            if (isOpen && canClose) {
                if (italicStarts.isNotEmpty()) {
                    val startItalic = italicStarts.removeAt(italicStarts.size - 1)
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), startItalic, length)
                }
                openTokens.remove("_")
                cursor += 1
                continue
            } else if (!isOpen && canOpen && hasCloser(text, cursor + 1, "_")) {
                italicStarts.add(length)
                openTokens.add("_")
                cursor += 1
                continue
            }
        }

        // 7. Superscript: ^text^
        if (text[cursor] == '^') {
            val isOpen = openTokens.contains("^")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (superStarts.isNotEmpty()) {
                    val start = superStarts.removeAt(superStarts.size - 1)
                    addStyle(SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 10.sp), start, length)
                }
                openTokens.remove("^")
                cursor += 1
                continue
            } else if (!isOpen && cursor + 1 < len && !text[cursor + 1].isWhitespace() && hasCloser(text, cursor + 1, "^")) {
                superStarts.add(length)
                openTokens.add("^")
                cursor += 1
                continue
            }
        }

        // 8. Subscript: ~text~ (lone tilde)
        if (text[cursor] == '~' && !remainder.startsWith("~~")) {
            val isOpen = openTokens.contains("~")
            val canClose = cursor > 0 && !text[cursor - 1].isWhitespace()
            if (isOpen && canClose) {
                if (subStarts.isNotEmpty()) {
                    val start = subStarts.removeAt(subStarts.size - 1)
                    addStyle(SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 10.sp), start, length)
                }
                openTokens.remove("~")
                cursor += 1
                continue
            } else if (!isOpen && cursor + 1 < len && !text[cursor + 1].isWhitespace() && hasCloser(text, cursor + 1, "~")) {
                subStarts.add(length)
                openTokens.add("~")
                cursor += 1
                continue
            }
        }

        // 9. Custom semantic color / font style: {colorName}text{} or {.title2, brand}text{}
        if (text[cursor] == '{') {
            val closeBrace = text.indexOf('}', cursor + 1)
            if (closeBrace != -1) {
                val tagContent = text.substring(cursor + 1, closeBrace).trim()
                if (tagContent.isEmpty()) {
                    if (customStyleStarts.isNotEmpty()) {
                        val (start, style) = customStyleStarts.removeAt(customStyleStarts.size - 1)
                        addStyle(style, start, length)
                        cursor = closeBrace + 1
                        continue
                    }
                } else {
                    val spanStyle = parseStyleSpec(tagContent, theme)
                    if (spanStyle != null && text.indexOf("{}", closeBrace + 1) != -1) {
                        customStyleStarts.add(Pair(length, spanStyle))
                        cursor = closeBrace + 1
                        continue
                    }
                }
            }
        }

        append(text[cursor])
        cursor++
    }

    // Close any unclosed styles cleanly up to length
    while (boldStarts.isNotEmpty()) {
        val s = boldStarts.removeAt(boldStarts.size - 1)
        if (length > s) addStyle(SpanStyle(fontWeight = FontWeight.Bold), s, length)
    }
    while (italicStarts.isNotEmpty()) {
        val s = italicStarts.removeAt(italicStarts.size - 1)
        if (length > s) addStyle(SpanStyle(fontStyle = FontStyle.Italic), s, length)
    }
    while (strikeStarts.isNotEmpty()) {
        val s = strikeStarts.removeAt(strikeStarts.size - 1)
        if (length > s) addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), s, length)
    }
    while (underlineStarts.isNotEmpty()) {
        val s = underlineStarts.removeAt(underlineStarts.size - 1)
        if (length > s) addStyle(SpanStyle(textDecoration = TextDecoration.Underline), s, length)
    }
    while (customStyleStarts.isNotEmpty()) {
        val (s, style) = customStyleStarts.removeAt(customStyleStarts.size - 1)
        if (length > s) addStyle(style, s, length)
    }
}

private fun isWordChar(ch: Char): Boolean = ch.isLetterOrDigit() || ch == '_'
private fun isWordCharBefore(text: String, index: Int): Boolean = index > 0 && isWordChar(text[index - 1])
private fun isWordCharAfter(text: String, index: Int, offset: Int): Boolean =
    index + offset < text.length && isWordChar(text[index + offset])
private fun isWhitespaceAfter(text: String, index: Int, offset: Int): Boolean =
    index + offset >= text.length || text[index + offset].isWhitespace()

private fun hasCloser(text: String, startIndex: Int, token: String): Boolean {
    var search = startIndex
    val len = text.length
    while (search < len) {
        when (token) {
            "***" -> {
                val idx = text.indexOf("***", search)
                if (idx == -1) return false
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 3
            }
            "**" -> {
                val idx = text.indexOf("**", search)
                if (idx == -1) return false
                val isThreeBefore = idx > 0 && text[idx - 1] == '*'
                val isThreeAfter = idx + 2 < len && text[idx + 2] == '*'
                if (isThreeBefore || isThreeAfter) {
                    search = idx + 1
                    continue
                }
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 2
            }
            "*" -> {
                val idx = text.indexOf('*', search)
                if (idx == -1) return false
                val isTwoBefore = idx > 0 && text[idx - 1] == '*'
                val isTwoAfter = idx + 1 < len && text[idx + 1] == '*'
                if (isTwoBefore || isTwoAfter) {
                    search = idx + 1
                    continue
                }
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 1
            }
            "___" -> {
                val idx = text.indexOf("___", search)
                if (idx == -1) return false
                val canClose = !isWordCharAfter(text, idx, 3) && (idx > 0 && !text[idx - 1].isWhitespace())
                if (canClose) return true
                search = idx + 3
            }
            "__" -> {
                val idx = text.indexOf("__", search)
                if (idx == -1) return false
                val isThreeBefore = idx > 0 && text[idx - 1] == '_'
                val isThreeAfter = idx + 2 < len && text[idx + 2] == '_'
                if (isThreeBefore || isThreeAfter) {
                    search = idx + 1
                    continue
                }
                val canClose = !isWordCharAfter(text, idx, 2) && (idx > 0 && !text[idx - 1].isWhitespace())
                if (canClose) return true
                search = idx + 2
            }
            "_" -> {
                val idx = text.indexOf('_', search)
                if (idx == -1) return false
                val isTwoBefore = idx > 0 && text[idx - 1] == '_'
                val isTwoAfter = idx + 1 < len && text[idx + 1] == '_'
                if (isTwoBefore || isTwoAfter) {
                    search = idx + 1
                    continue
                }
                val canClose = !isWordCharAfter(text, idx, 1) && (idx > 0 && !text[idx - 1].isWhitespace())
                if (canClose) return true
                search = idx + 1
            }
            "~~" -> {
                val idx = text.indexOf("~~", search)
                if (idx == -1) return false
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 2
            }
            "++" -> {
                val idx = text.indexOf("++", search)
                if (idx == -1) return false
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 2
            }
            "^" -> {
                val idx = text.indexOf('^', search)
                if (idx == -1) return false
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 1
            }
            "~" -> {
                val idx = text.indexOf('~', search)
                if (idx == -1) return false
                val isTwoBefore = idx > 0 && text[idx - 1] == '~'
                val isTwoAfter = idx + 1 < len && text[idx + 1] == '~'
                if (isTwoBefore || isTwoAfter) {
                    search = idx + 1
                    continue
                }
                if (idx > 0 && !text[idx - 1].isWhitespace()) return true
                search = idx + 1
            }
            else -> return false
        }
    }
    return false
}

private fun isSemanticStyleToken(value: String): Boolean {
    if (value.isEmpty()) return false
    if (!value[0].isLetter()) return false
    return value.all { it.isLetterOrDigit() || it == '_' || it == '-' }
}

internal fun parseStyleSpec(spec: String, theme: MarkdownTheme = MarkdownTheme()): SpanStyle? {
    val tokens = spec.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) return null

    var color: Color? = null
    var background: Color? = null
    var fontWeight: FontWeight? = null
    var fontStyle: FontStyle? = null
    var fontSize: TextUnit = TextUnit.Unspecified
    var fontFamily: FontFamily? = null
    var textDecoration: TextDecoration? = null
    var matchedAny = false

    val customFontsLower = if (theme.customInlineFonts.isNotEmpty()) {
        theme.customInlineFonts.entries.associate { it.key.lowercase() to it.value }
    } else emptyMap()

    for (rawToken in tokens) {
        val token = rawToken.trim()
        val lower = token.lowercase()
        if (token.startsWith(".")) {
            val fontToken = token.removePrefix(".").trim()
            if (!isSemanticStyleToken(fontToken)) return null
            val clean = fontToken.lowercase()
            val customFont = customFontsLower[clean]
            if (customFont != null) {
                if (customFont.fontSize != TextUnit.Unspecified) fontSize = customFont.fontSize
                if (customFont.fontWeight != null) fontWeight = customFont.fontWeight
                if (customFont.fontStyle != null) fontStyle = customFont.fontStyle
                if (customFont.fontFamily != null) fontFamily = customFont.fontFamily
                if (customFont.textDecoration != null) textDecoration = customFont.textDecoration
                if (customFont.color != Color.Unspecified && color == null) color = customFont.color
                if (customFont.background != Color.Unspecified && background == null) background = customFont.background
                matchedAny = true
            } else {
                when (clean) {
                    "bold" -> {
                        fontWeight = FontWeight.Bold
                        matchedAny = true
                    }
                    "semibold" -> {
                        fontWeight = FontWeight.SemiBold
                        matchedAny = true
                    }
                    "medium" -> {
                        fontWeight = FontWeight.Medium
                        matchedAny = true
                    }
                    "light" -> {
                        fontWeight = FontWeight.Light
                        matchedAny = true
                    }
                    "italic" -> {
                        fontStyle = FontStyle.Italic
                        matchedAny = true
                    }
                    "underline" -> {
                        textDecoration = TextDecoration.Underline
                        matchedAny = true
                    }
                    "strikethrough", "strike" -> {
                        textDecoration = TextDecoration.LineThrough
                        matchedAny = true
                    }
                    "monospaced", "monospace", "code" -> {
                        fontFamily = FontFamily.Monospace
                        matchedAny = true
                    }
                    "largetitle" -> {
                        fontSize = 32.sp
                        if (fontWeight == null) fontWeight = FontWeight.Bold
                        matchedAny = true
                    }
                    "title" -> {
                        fontSize = 24.sp
                        if (fontWeight == null) fontWeight = FontWeight.Bold
                        matchedAny = true
                    }
                    "title2" -> {
                        fontSize = 20.sp
                        if (fontWeight == null) fontWeight = FontWeight.SemiBold
                        matchedAny = true
                    }
                    "title3" -> {
                        fontSize = 18.sp
                        if (fontWeight == null) fontWeight = FontWeight.SemiBold
                        matchedAny = true
                    }
                    "headline" -> {
                        fontSize = 16.sp
                        if (fontWeight == null) fontWeight = FontWeight.SemiBold
                        matchedAny = true
                    }
                    "subheadline" -> {
                        fontSize = 14.sp
                        if (fontWeight == null) fontWeight = FontWeight.Medium
                        matchedAny = true
                    }
                    "body" -> {
                        fontSize = 15.sp
                        matchedAny = true
                    }
                    "callout" -> {
                        fontSize = 14.sp
                        matchedAny = true
                    }
                    "caption", "caption2" -> {
                        fontSize = if (clean == "caption2") 11.sp else 12.sp
                        matchedAny = true
                    }
                    "footnote" -> {
                        fontSize = 11.sp
                        matchedAny = true
                    }
                    else -> return null
                }
            }
        } else if (lower.startsWith("bg:") || lower.startsWith("background:")) {
            val bgToken = token.substringAfter(':').trim()
            if (!isSemanticStyleToken(bgToken)) return null
            val parsedBg = parseNamedColor(bgToken, theme)
            if (parsedBg != null) {
                background = parsedBg
                matchedAny = true
            } else {
                return null
            }
        } else if (lower.startsWith("color:")) {
            val colToken = token.substringAfter(':').trim()
            if (!isSemanticStyleToken(colToken)) return null
            val parsedColor = parseNamedColor(colToken, theme)
            if (parsedColor != null) {
                color = parsedColor
                matchedAny = true
            } else {
                return null
            }
        } else {
            if (!isSemanticStyleToken(token)) return null
            val parsedColor = parseNamedColor(token, theme)
            if (parsedColor != null) {
                color = parsedColor
                matchedAny = true
            } else {
                return null
            }
        }
    }

    if (!matchedAny) return null
    return SpanStyle(
        color = color ?: Color.Unspecified,
        background = background ?: Color.Unspecified,
        fontSize = fontSize,
        fontWeight = fontWeight,
        fontStyle = fontStyle,
        fontFamily = fontFamily,
        textDecoration = textDecoration
    )
}

private fun parseNamedColor(name: String, theme: MarkdownTheme = MarkdownTheme()): Color? {
    val clean = name.lowercase().trim()
    // 1. Host-registered custom semantic palette takes precedence
    theme.customInlineColors.entries.firstOrNull { it.key.equals(clean, ignoreCase = true) }?.let {
        return it.value
    }
    // 2. Built-in semantic and palette colors (direct #hex / rgb / hsl literals are disallowed)
    return when (clean) {
        "red" -> Color(0xFFE53935)
        "blue" -> Color(0xFF1E88E5)
        "green" -> Color(0xFF43A047)
        "purple" -> Color(0xFF8E24AA)
        "orange" -> Color(0xFFFB8C00)
        "yellow" -> Color(0xFFFDD835)
        "pink" -> Color(0xFFD81B60)
        "teal", "cyan" -> Color(0xFF00897B)
        "indigo" -> Color(0xFF3949AB)
        "gray", "grey", "muted" -> Color(0xFF757575)
        "black", "block" -> Color(0xFF000000)
        "white" -> Color(0xFFFFFFFF)
        "clear" -> Color.Transparent
        "primary", "defaulttextcolor" -> theme.colors.onSurface
        "secondary" -> theme.colors.onSurfaceSecondary
        "tertiary" -> theme.colors.onSurfaceSecondary.copy(alpha = 0.7f)
        "accent" -> theme.colors.primary
        "cardbackground", "defaultbackground" -> theme.colors.surface
        "border" -> theme.colors.border
        "shadow" -> Color.Black.copy(alpha = 0.06f)
        "positivebackground" -> theme.colors.positiveBackground
        "positiveborder" -> theme.colors.positiveBorder
        "neutralbackground" -> theme.colors.neutralBackground
        "neutralborder" -> theme.colors.neutralBorder
        "negativebackground" -> theme.colors.negativeBackground
        "negativeborder" -> theme.colors.negativeBorder
        "selectedbackground" -> theme.colors.primary
        "selectedtextcolor" -> Color.White
        "codebackground" -> theme.colors.codeBackground
        "codetext" -> theme.colors.codeText
        else -> null
    }
}
