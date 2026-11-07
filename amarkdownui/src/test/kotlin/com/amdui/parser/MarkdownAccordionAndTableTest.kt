package com.amdui.parser

import com.amdui.entity.MarkdownAccordion
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownAccordionAndTableTest {

    private fun parseToBlocks(markdown: String): List<MarkdownBlockType> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return accumulator.getResult()
    }

    // MARK: - Accordion Two-Zone Parsing

    @Test
    fun testTwoZoneAccordionParsingWithInitiallyOpen() {
        val md = """
            ^^^ faqSection [open]
            ### Frequently Asked Questions
            vvv
            Here is the detailed answer explaining the return policy and warranty.
            ^^^
        """.trimIndent()

        val blocks = parseToBlocks(md)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.AccordionBlock)

        val accBlock = blocks[0] as MarkdownBlockType.AccordionBlock
        val accordion = accBlock.accordion
        assertEquals("faqSection", accordion.id)
        assertTrue(accordion.initiallyOpen)
        assertEquals(MarkdownAccordion.Style.Chevron, accordion.style)
        assertEquals("Frequently Asked Questions", accordion.title)

        // Default view contains the header
        assertEquals(1, accordion.defaultView.size)
        assertTrue(accordion.defaultView[0] is MarkdownBlockType.Header)

        // Expanded view contains the paragraph body
        assertEquals(1, accordion.expandedView.size)
        assertTrue(accordion.expandedView[0] is MarkdownBlockType.Paragraph)
    }

    @Test
    fun testShowMoreAccordionStyle() {
        val md = """
            ^^^ bioDisclosure [showmore]
            **Author Bio**
            vvv
            Full bibliography and list of publications.
            ^^^
        """.trimIndent()

        val blocks = parseToBlocks(md)
        val acc = (blocks[0] as MarkdownBlockType.AccordionBlock).accordion
        assertEquals("bioDisclosure", acc.id)
        assertFalse(acc.initiallyOpen)
        assertEquals(MarkdownAccordion.Style.ShowMore, acc.style)
        assertEquals("Author Bio", acc.title)
    }

    // MARK: - Pipe Table Parsing and Alignment

    @Test
    fun testPipeTableAlignmentParsing() {
        val md = """
            | Feature | Status | Priority |
            | :--- | :---: | ---: |
            | Dark Theme | Complete | High |
            | RTL Support | In Progress | Medium |
            | Audio Player | Planned | Low |
        """.trimIndent()

        var tableTag: MarkdownTag.Table? = null
        val rows = mutableListOf<MarkdownTag.TableRow>()

        val parser = MarkdownSAXParser()
        parser.listener = object : MarkdownSAXParserListener {
            override fun onStartElement(tag: MarkdownTag, lineNumber: Int) {
                if (tag is MarkdownTag.Table) tableTag = tag
                if (tag is MarkdownTag.TableRow) rows.add(tag)
            }
            override fun onEndElement(tag: MarkdownTag, lineNumber: Int) {}
            override fun onCharacters(text: String, lineNumber: Int) {}
        }
        parser.parse(md)

        assertNotNull(tableTag)
        assertEquals(listOf("Feature", "Status", "Priority"), tableTag!!.headers)
        assertEquals(3, tableTag!!.alignments.size)
        assertEquals(MarkdownTag.TableAlignment.Left, tableTag!!.alignments[0])
        assertEquals(MarkdownTag.TableAlignment.Center, tableTag!!.alignments[1])
        assertEquals(MarkdownTag.TableAlignment.Right, tableTag!!.alignments[2])

        assertEquals(3, rows.size)
        assertEquals(listOf("Dark Theme", "Complete", "High"), rows[0].cells)
        assertEquals(listOf("RTL Support", "In Progress", "Medium"), rows[1].cells)
        assertEquals(listOf("Audio Player", "Planned", "Low"), rows[2].cells)
    }

    // MARK: - Carousel Container Parsing

    @Test
    fun testCarouselContainerParsing() {
        val md = """
            ::: carousel
            ::: card
            ### Card 1
            :::
            ::: card
            ### Card 2
            :::
            ::: card
            ### Card 3
            :::
            :::
        """.trimIndent()

        val blocks = parseToBlocks(md)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.GroupBlock)

        val group = blocks[0] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Layout.Carousel, group.layout)
        assertEquals(3, group.children.size)
        assertTrue(group.children.all { it is MarkdownBlockType.GroupBlock && (it as MarkdownBlockType.GroupBlock).style == MarkdownGroup.Style.Card })
    }

    // MARK: - Skeleton Placeholder Container Parsing

    @Test
    fun testSkeletonPlaceholderParsing() {
        val md = """
            ::: skeleton
            ### Loading metric...
            Price placeholder
            :::
        """.trimIndent()

        val blocks = parseToBlocks(md)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.GroupBlock)

        val group = blocks[0] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Skeleton, group.style)
    }
}
