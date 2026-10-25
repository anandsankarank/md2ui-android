package com.amdui.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInlineParserTest {

    private val linkColor = Color.Blue
    private val codeBgColor = Color.DarkGray
    private val codeTextColor = Color.White

    private fun parse(text: String) = parseInlineMarkdown(text, linkColor, codeBgColor, codeTextColor)

    @Test
    fun testBasicBoldAsterisk() {
        val annotated = parse("**Residential**")
        assertEquals("Residential", annotated.text)
        val boldSpan = annotated.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold }
        assertNotNull("Should have bold style", boldSpan)
        assertEquals(0, boldSpan?.start)
        assertEquals(11, boldSpan?.end)
    }

    @Test
    fun testBasicBoldUnderscore() {
        val annotated = parse("__Roam__")
        assertEquals("Roam", annotated.text)
        val boldSpan = annotated.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold }
        assertNotNull("Should have bold style", boldSpan)
        assertEquals(0, boldSpan?.start)
        assertEquals(4, boldSpan?.end)
    }

    @Test
    fun testBasicItalicAsterisk() {
        val annotated = parse("*italic emphasis*")
        assertEquals("italic emphasis", annotated.text)
        val italicSpan = annotated.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic }
        assertNotNull("Should have italic style", italicSpan)
        assertEquals(0, italicSpan?.start)
        assertEquals(15, italicSpan?.end)
    }

    @Test
    fun testBasicItalicUnderscore() {
        val annotated = parse("_italic emphasis_")
        assertEquals("italic emphasis", annotated.text)
        val italicSpan = annotated.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic }
        assertNotNull("Should have italic style", italicSpan)
        assertEquals(0, italicSpan?.start)
        assertEquals(15, italicSpan?.end)
    }

    @Test
    fun testBoldItalicTripleAsterisk() {
        val annotated = parse("***bold italic***")
        assertEquals("bold italic", annotated.text)
        val boldSpan = annotated.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold }
        val italicSpan = annotated.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic }
        assertNotNull("Should have bold style", boldSpan)
        assertNotNull("Should have italic style", italicSpan)
        assertEquals(0, boldSpan?.start)
        assertEquals(11, boldSpan?.end)
        assertEquals(0, italicSpan?.start)
        assertEquals(11, italicSpan?.end)
    }

    @Test
    fun testBoldItalicTripleUnderscore() {
        val annotated = parse("___bold italic___")
        assertEquals("bold italic", annotated.text)
        val boldSpan = annotated.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold }
        val italicSpan = annotated.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic }
        assertNotNull("Should have bold style", boldSpan)
        assertNotNull("Should have italic style", italicSpan)
        assertEquals(0, boldSpan?.start)
        assertEquals(11, boldSpan?.end)
        assertEquals(0, italicSpan?.start)
        assertEquals(11, italicSpan?.end)
    }

    @Test
    fun testBoldItalicCombinations() {
        // **_bold italic_**
        val a1 = parse("**_bold italic_**")
        assertEquals("bold italic", a1.text)
        assertNotNull("a1 bold", a1.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold })
        assertNotNull("a1 italic", a1.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic })

        // _**bold italic**_
        val a2 = parse("_**bold italic**_")
        assertEquals("bold italic", a2.text)
        assertNotNull("a2 bold", a2.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold })
        assertNotNull("a2 italic", a2.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic })

        // *__bold italic__*
        val a3 = parse("*__bold italic__*")
        assertEquals("bold italic", a3.text)
        assertNotNull("a3 bold", a3.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold })
        assertNotNull("a3 italic", a3.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic })

        // __*bold italic*__
        val a4 = parse("__*bold italic*__")
        assertEquals("bold italic", a4.text)
        assertNotNull("a4 bold", a4.spanStyles.firstOrNull { it.item.fontWeight == FontWeight.Bold })
        assertNotNull("a4 italic", a4.spanStyles.firstOrNull { it.item.fontStyle == FontStyle.Italic })
    }

    @Test
    fun testMultiStyleLine() {
        val line = "- **Bold text**, *italic emphasis*, and ***bold italic***"
        val annotated = parse(line)
        assertEquals("- Bold text, italic emphasis, and bold italic", annotated.text)

        val boldSpans = annotated.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }
        val italicSpans = annotated.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }

        // "Bold text" is at index 2..11
        assertTrue("Bold text span found", boldSpans.any { it.start == 2 && it.end == 11 })

        // "italic emphasis" is at index 13..28
        assertTrue("Italic emphasis span found", italicSpans.any { it.start == 13 && it.end == 28 })

        // "bold italic" is at index 34..45
        assertTrue("Bold italic bold span found", boldSpans.any { it.start == 34 && it.end == 45 })
        assertTrue("Bold italic italic span found", italicSpans.any { it.start == 34 && it.end == 45 })
    }

    @Test
    fun testSnakeCaseNotItalic() {
        val annotated = parse("val my_variable_name = 123")
        assertEquals("val my_variable_name = 123", annotated.text)
        assertTrue("No span styles for snake_case", annotated.spanStyles.isEmpty())
    }

    @Test
    fun testUnclosedAsterisks() {
        val annotated = parse("2 * 3 = 6")
        assertEquals("2 * 3 = 6", annotated.text)
        assertTrue("No span styles for lone asterisk math", annotated.spanStyles.isEmpty())
    }

    @Test
    fun testStrikethroughAndUnderline() {
        val annotated = parse("~~deleted~~ and ++added++")
        assertEquals("deleted and added", annotated.text)
        val strike = annotated.spanStyles.firstOrNull { it.item.textDecoration == TextDecoration.LineThrough }
        val under = annotated.spanStyles.firstOrNull { it.item.textDecoration == TextDecoration.Underline }
        assertNotNull("Strike span found", strike)
        assertNotNull("Underline span found", under)
        assertEquals(0, strike?.start)
        assertEquals(7, strike?.end)
        assertEquals(12, under?.start)
        assertEquals(17, under?.end)
    }

    @Test
    fun testSuperscriptAndSubscript() {
        val annotated = parse("mc^2^ and H~2~O")
        assertEquals("mc2 and H2O", annotated.text)
        val sup = annotated.spanStyles.firstOrNull { it.item.baselineShift == BaselineShift.Superscript }
        val sub = annotated.spanStyles.firstOrNull { it.item.baselineShift == BaselineShift.Subscript }
        assertNotNull("Superscript found", sup)
        assertNotNull("Subscript found", sub)
        assertEquals(2, sup?.start)
        assertEquals(3, sup?.end)
        assertEquals(9, sub?.start)
        assertEquals(10, sub?.end)
    }

    @Test
    fun testCodeSpan() {
        val annotated = parse("Use `val x = 1` here")
        assertEquals("Use val x = 1 here", annotated.text)
        val codeSpan = annotated.spanStyles.firstOrNull { it.item.fontFamily == FontFamily.Monospace }
        assertNotNull("Code span found", codeSpan)
        assertEquals(4, codeSpan?.start)
        assertEquals(13, codeSpan?.end)
    }

    @Test
    fun testLink() {
        val annotated = parse("[Google](https://google.com)")
        assertEquals("Google", annotated.text)
        val linkStyle = annotated.spanStyles.firstOrNull { it.item.color == linkColor }
        assertNotNull("Link style found", linkStyle)
        val annotations = annotated.getStringAnnotations(tag = "URL", start = 0, end = 6)
        assertEquals(1, annotations.size)
        assertEquals("https://google.com", annotations[0].item)
    }
}
