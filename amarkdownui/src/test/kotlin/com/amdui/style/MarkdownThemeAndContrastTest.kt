package com.amdui.style

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.amdui.entity.MarkdownBlockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownThemeAndContrastTest {

    @Test
    fun testDefaultMarkdownColorsAndSemanticTokens() {
        val colors = MarkdownColors()
        assertEquals(Color(0xFF2563EB), colors.primary)
        assertEquals(Color(0xFF4B5563), colors.secondary)
        assertEquals(Color(0xFFFAFAFA), colors.background)
        assertEquals(Color(0xFFFFFFFF), colors.surface)
        assertEquals(Color(0xFF111827), colors.onSurface)

        // Semantic status tokens
        assertEquals(Color(0xFFDEF7EC), colors.positiveBackground)
        assertEquals(Color(0xFF31C48D), colors.positiveBorder)
        assertEquals(Color(0xFF03543F), colors.positiveText)

        assertEquals(Color(0xFFFDE8E8), colors.negativeBackground)
        assertEquals(Color(0xFFF98080), colors.negativeBorder)
        assertEquals(Color(0xFF9B1C1C), colors.negativeText)

        assertEquals(Color(0xFFF3F4F6), colors.neutralBackground)
        assertEquals(Color(0xFFD1D5DB), colors.neutralBorder)
        assertEquals(Color(0xFF374151), colors.neutralText)
    }

    @Test
    fun testCustomMarkdownColorsOverride() {
        val customColors = MarkdownColors(
            primary = Color(0xFF6366F1),
            surface = Color(0xFF1E293B),
            onSurface = Color(0xFFF8FAFC)
        )
        assertEquals(Color(0xFF6366F1), customColors.primary)
        assertEquals(Color(0xFF1E293B), customColors.surface)
        assertEquals(Color(0xFFF8FAFC), customColors.onSurface)
        // Non-overridden fallback to defaults
        assertEquals(Color(0xFFDEF7EC), customColors.positiveBackground)
    }

    @Test
    fun testDefaultMarkdownDimensionsConformToADR() {
        val dims = MarkdownDimensions()
        assertEquals(16.dp, dims.contentSpacing)
        assertEquals(16.dp, dims.cardPadding)
        assertEquals(14.dp, dims.compactCardPaddingHorizontal)
        assertEquals(12.dp, dims.compactCardPaddingVertical)
        assertEquals(12.dp, dims.cardCornerRadius)
        assertEquals(720.dp, dims.maxParagraphWidth)
        assertEquals(540.dp, dims.maxFormWidth)
        assertEquals(140.dp, dims.gridMinCellWidth)
    }

    @Test
    fun testCustomMarkdownDimensionsOverride() {
        val customDims = MarkdownDimensions(
            cardPadding = 24.dp,
            cardCornerRadius = 16.dp,
            maxFormWidth = 600.dp
        )
        assertEquals(24.dp, customDims.cardPadding)
        assertEquals(16.dp, customDims.cardCornerRadius)
        assertEquals(600.dp, customDims.maxFormWidth)
        assertEquals(16.dp, customDims.contentSpacing)
    }

    @Test
    fun testLuminanceEvaluationForTheme() {
        val lightTheme = MarkdownTheme()
        // onSurface is 0xFF111827 (dark text -> light background)
        val lightLum = lightTheme.colors.onSurface.luminance()
        assertTrue("onSurface luminance of dark text should be <= 0.5f", lightLum <= 0.5f)

        val darkTheme = MarkdownTheme(
            colors = MarkdownColors(
                surface = Color(0xFF121212),
                onSurface = Color(0xFFFFFFFF)
            )
        )
        val darkLum = darkTheme.colors.onSurface.luminance()
        assertTrue("onSurface luminance of white text should be > 0.5f", darkLum > 0.5f)
    }

    @Test
    fun testBlockConfigurationContext() {
        val dividerBlock = MarkdownBlockType.DividerBlock(isFullBleed = true)
        val config = MarkdownBlockConfiguration(
            block = dividerBlock,
            defaultContent = { }
        )
        assertEquals(dividerBlock, config.block)
        assertTrue(config.block is MarkdownBlockType.DividerBlock)
        assertTrue((config.block as MarkdownBlockType.DividerBlock).isFullBleed)
        assertNotNull(config.defaultContent)
    }
}
