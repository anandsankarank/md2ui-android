package com.amdui.style

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Curated theme tokens for AMarkdownUI in Jetpack Compose (ADR 008, 010).
 */
@Immutable
data class MarkdownColors(
    val primary: Color = Color(0xFF2563EB),
    val secondary: Color = Color(0xFF4B5563),
    val background: Color = Color(0xFFFAFAFA),
    val surface: Color = Color(0xFFFFFFFF),
    val surfaceVariant: Color = Color(0xFFF3F4F6),
    val onSurface: Color = Color(0xFF111827),
    val onSurfaceSecondary: Color = Color(0xFF6B7280),
    val border: Color = Color(0xFFE5E7EB),
    val divider: Color = Color(0xFFE5E7EB),
    val codeBackground: Color = Color(0xFFF3F4F6),
    val codeText: Color = Color(0xFF1F2937),
    val positiveBackground: Color = Color(0xFFDEF7EC),
    val positiveBorder: Color = Color(0xFF31C48D),
    val positiveText: Color = Color(0xFF03543F),
    val negativeBackground: Color = Color(0xFFFDE8E8),
    val negativeBorder: Color = Color(0xFFF98080),
    val negativeText: Color = Color(0xFF9B1C1C),
    val neutralBackground: Color = Color(0xFFF3F4F6),
    val neutralBorder: Color = Color(0xFFD1D5DB),
    val neutralText: Color = Color(0xFF374151)
)

@Immutable
data class MarkdownDimensions(
    val contentSpacing: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val compactCardPaddingHorizontal: Dp = 14.dp,
    val compactCardPaddingVertical: Dp = 12.dp,
    val cardCornerRadius: Dp = 12.dp,
    val maxParagraphWidth: Dp = 720.dp,
    val maxFormWidth: Dp = 540.dp,
    val gridMinCellWidth: Dp = 140.dp
)

@Immutable
data class MarkdownTheme(
    val colors: MarkdownColors = MarkdownColors(),
    val dimensions: MarkdownDimensions = MarkdownDimensions(),
    /**
     * Host-registered semantic color names for inline `{colorName}text{}` and `{bg:colorName}text{}` spans.
     * Raw hex/RGB/HSL literals are disallowed in `.mdui` markup; register custom tokens here instead.
     */
    val customInlineColors: Map<String, Color> = emptyMap(),
    /**
     * Host-registered semantic font styles for inline `{.styleName}text{}` spans.
     */
    val customInlineFonts: Map<String, SpanStyle> = emptyMap()
)

val LocalMarkdownTheme = staticCompositionLocalOf { MarkdownTheme() }
val LocalIsDarkBackground = compositionLocalOf { false }

/**
 * Built-in dark-mode color palette used automatically when system dark mode is active
 * and the host has not provided a custom dark [MarkdownTheme].
 */
fun darkMarkdownColors(): MarkdownColors = MarkdownColors(
    primary = Color(0xFF60A5FA),
    secondary = Color(0xFF9CA3AF),
    background = Color(0xFF0F172A),
    surface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFF334155),
    onSurface = Color(0xFFF8FAFC),
    onSurfaceSecondary = Color(0xFF94A3B8),
    border = Color(0xFF334155),
    divider = Color(0xFF334155),
    codeBackground = Color(0xFF0F172A),
    codeText = Color(0xFFE2E8F0),
    positiveBackground = Color(0xFF064E3B),
    positiveBorder = Color(0xFF10B981),
    positiveText = Color(0xFFA7F3D0),
    negativeBackground = Color(0xFF7F1D1D),
    negativeBorder = Color(0xFFEF4444),
    negativeText = Color(0xFFFECACA),
    neutralBackground = Color(0xFF334155),
    neutralBorder = Color(0xFF475569),
    neutralText = Color(0xFFE2E8F0)
)

fun darkMarkdownTheme(): MarkdownTheme = MarkdownTheme(colors = darkMarkdownColors())

@Composable
fun MarkdownThemeProvider(
    theme: MarkdownTheme = MarkdownTheme(),
    isDark: Boolean? = null,
    content: @Composable () -> Unit
) {
    val isDarkBackground = isDark ?: (theme.colors.onSurface.luminance() > 0.5f)
    CompositionLocalProvider(
        LocalMarkdownTheme provides theme,
        LocalIsDarkBackground provides isDarkBackground,
        content = content
    )
}
