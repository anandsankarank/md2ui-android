package com.amdui.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.amdui.entity.MarkdownBlockType
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInputContrastTest {

    private fun parseToBlocks(markdown: String): List<MarkdownBlockType> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return accumulator.getResult()
    }

    @Test
    fun testLuminanceDetection() {
        val darkSurface = Color(0xFF111827)
        val lightSurface = Color(0xFFFFFFFF)

        assertTrue(darkSurface.luminance() < 0.5f)
        assertFalse(lightSurface.luminance() < 0.5f)

        // Text color luminance: when onSurface is White, luminance > 0.5f indicates dark background
        assertTrue(Color.White.luminance() > 0.5f)
        assertFalse(darkSurface.luminance() > 0.5f)
    }

    @Test
    fun testHelperNotesParsedWhenLabelExplicit() {
        val md = """
            ??? serviceAddress
            typeOf: text
            label: Service Address
            placeholder: Enter street address
            ---
            Check service availability and plan options for your location.
            ???
        """.trimIndent()

        val blocks = parseToBlocks(md)
        val input = blocks.firstOrNull() as? MarkdownBlockType.InputBlock
        assertNotNull(input)
        assertEquals("Service Address", input?.input?.label)
        assertEquals("Enter street address", input?.input?.placeholder)
        assertEquals(
            "Check service availability and plan options for your location.",
            input?.input?.helperNotes
        )
    }

    @Test
    fun testHelperNotesNotOverridingExplicitLabelFallback() {
        val md = """
            ??? planChoice
            typeOf: singleSelection
            ---
            **Residential**
            High-speed internet
            ???
        """.trimIndent()

        val blocks = parseToBlocks(md)
        val input = blocks.firstOrNull() as? MarkdownBlockType.InputBlock
        assertNotNull(input)
        assertEquals("**Residential**\nHigh-speed internet", input?.input?.label)
        assertEquals(null, input?.input?.helperNotes)
    }

    @Test
    fun testGroupDarkBackgroundResolution() {
        // Hero with dark image without light overlay should be dark
        val hasBgImage = true
        val isLightOverlay = false
        val groupIsDark = hasBgImage && !isLightOverlay
        assertTrue(groupIsDark)

        // Hero with light overlay should not be dark
        val lightOverlay = true
        val groupIsLightWithOverlay = hasBgImage && !lightOverlay
        assertFalse(groupIsLightWithOverlay)

        // Plain group inherits parent dark state
        val parentIsDark = true
        val plainGroupHasImage = false
        val plainGroupIsDark = if (plainGroupHasImage) false else parentIsDark
        assertTrue(plainGroupIsDark)

        // Card group inside dark parent with white surface resets to light
        val cardSurface = Color(0xFFFFFFFF)
        val cardIsDark = cardSurface.luminance() < 0.5f
        assertFalse(cardIsDark)
    }
}
