package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownLoopExpansionTest {

    private fun parseToBlocks(markdown: String): Pair<MarkdownSAXParser, List<MarkdownBlockType>> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return Pair(parser, accumulator.getResult())
    }

    @Test
    fun testSimpleLoopExpansionWithObjectRecords() {
        val md = """
            @albums([
              { "title": "Abbey Road", "year": "1969" },
              { "title": "Let It Be", "year": "1970" }
            ])

            ~~~ albums as album
            ### {{ album.title }} ({{ album.year }})
            ~~~
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        assertTrue(parser.parsedRecords.containsKey("albums"))
        assertEquals(2, parser.parsedRecords["albums"]?.size)

        val headers = blocks.filterIsInstance<MarkdownBlockType.Header>()
        assertEquals(2, headers.size)
        assertEquals("Abbey Road (1969)", headers[0].text)
        assertEquals("Let It Be (1970)", headers[1].text)
    }

    @Test
    fun testLoopExpansionWithMetadataVariables() {
        val md = """
            @items([
              { "name": "Item A" },
              { "name": "Item B" },
              { "name": "Item C" }
            ])

            ~~~ items as item
            ### {{ item.name }} - Index {{ ${'$'}loop.index1 }} of {{ ${'$'}loop.count }}
            ~~~
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val headers = blocks.filterIsInstance<MarkdownBlockType.Header>()
        assertEquals(3, headers.size)
        assertEquals("Item A - Index 1 of 3", headers[0].text)
        assertEquals("Item B - Index 2 of 3", headers[1].text)
        assertEquals("Item C - Index 3 of 3", headers[2].text)
    }

    @Test
    fun testLoopScopedConditionals() {
        val md = """
            @tasks([
              { "title": "Task 1", "done": true },
              { "title": "Task 2", "done": false }
            ])

            ~~~ tasks as task
            ||| task.done == true
            ### Completed: {{ task.title }}
            else:
            ### Pending: {{ task.title }}
            |||
            ~~~
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val headers = blocks.filterIsInstance<MarkdownBlockType.Header>()
        assertEquals(2, headers.size)
        assertEquals("Completed: Task 1", headers[0].text)
        assertEquals("Pending: Task 2", headers[1].text)
    }

    @Test
    fun testNestedLoopsExpansion() {
        val md = """
            @categories([
              {
                "name": "Frontend",
                "skills": [ { "name": "Compose" }, { "name": "SwiftUI" } ]
              },
              {
                "name": "Backend",
                "skills": [ { "name": "Kotlin" }, { "name": "Rust" } ]
              }
            ])

            ~~~ categories as cat
            ## Category: {{ cat.name }}
            ~~~ cat.skills as skill
            ### Skill: {{ skill.name }}
            ~~~
            ~~~
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val h2s = blocks.filterIsInstance<MarkdownBlockType.Header>().filter { it.level == 2 }
        assertEquals(2, h2s.size)
        assertEquals("Category: Frontend", h2s[0].text)
        assertEquals("Category: Backend", h2s[1].text)

        val h3s = blocks.filterIsInstance<MarkdownBlockType.Header>().filter { it.level == 3 }
        assertEquals(4, h3s.size)
        assertEquals("Skill: Compose", h3s[0].text)
        assertEquals("Skill: SwiftUI", h3s[1].text)
        assertEquals("Skill: Kotlin", h3s[2].text)
        assertEquals("Skill: Rust", h3s[3].text)
    }
}
