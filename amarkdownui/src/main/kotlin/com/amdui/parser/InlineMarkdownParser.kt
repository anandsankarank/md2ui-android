package com.amdui.parser

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.amdui.entity.MarkdownVariable

/**
 * Dedicated parser module facade for inline markdown parsing and `{{key}}` interpolation (RFC §3.1).
 */
object InlineMarkdownParser {
    fun resolveInterpolation(
        raw: String,
        variables: Map<String, MarkdownVariable>,
        forTemplate: Boolean = false
    ): String = com.amdui.ui.resolveInterpolation(raw, variables, forTemplate)

    fun applyFormat(
        format: String,
        value: String,
        numVal: Double? = null,
        variable: MarkdownVariable? = null,
        referenceTimestampMs: Long? = null
    ): String = com.amdui.ui.applyFormat(format, value, numVal, variable, referenceTimestampMs)

    fun resetCountdownAnchors() = com.amdui.ui.resetCountdownAnchors()

    fun parseInlineMarkdown(
        text: String,
        linkColor: Color = Color(0xFF6200EE),
        codeBgColor: Color = Color(0xFFF3F4F6),
        codeTextColor: Color = Color(0xFF1F2937)
    ): AnnotatedString = com.amdui.ui.parseInlineMarkdown(text, linkColor, codeBgColor, codeTextColor)

    fun parseStyleSpec(spec: String): SpanStyle? = com.amdui.ui.parseStyleSpec(spec)
}

