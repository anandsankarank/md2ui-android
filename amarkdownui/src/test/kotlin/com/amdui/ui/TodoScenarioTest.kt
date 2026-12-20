package com.amdui.ui

import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownArithmeticEvaluator
import com.amdui.parser.MarkdownArrayActionEngine
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodoScenarioTest {

    private fun parseToBlocks(markdown: String): Pair<MarkdownSAXParser, List<MarkdownBlockType>> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return Pair(parser, accumulator.getResult())
    }

    @Test
    fun testSingleLineGroupInGridDoesNotNestDocument() {
        val md = """
            @tasks([
              { "id": "task-1", "title": "Task 1", "isCompleted": false },
              { "id": "task-2", "title": "Task 2", "isCompleted": false },
              { "id": "task-3", "title": "Task 3", "isCompleted": false }
            ])
            @totalTasks(tasks.count)
            @completedTasks(tasks.completedCount)
            @pendingTasks(tasks.pendingCount)
            @completionPercent(totalTasks > 0 ? round((completedTasks * 100) / totalTasks) : 0)

            # ✅ Sprint Task Tracker

            ::: card
            ### 📊 Task Summary

            ::: grid
            ::: neutralCard ### {{ totalTasks }} | **Total Tasks**
            ::: neutralCard ### {{ completedTasks }} | **Completed**
            ::: neutralCard ### {{ pendingTasks }} | **Pending**
            ::: neutralCard ### {{ completionPercent }}% | **Progress**
            :::

            ***

            ### {{ completedTasks }} / {{ totalTasks }} Tasks Done
            :::

            ## Tasks
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)

        // Verify top-level blocks are Header, Card, and Header ("Tasks")
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.Header)
        assertTrue(blocks[1] is MarkdownBlockType.GroupBlock)
        assertTrue(blocks[2] is MarkdownBlockType.Header)

        val card = blocks[1] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Card, card.style)

        // Card should have 4 children: Header, Grid, Divider, Header
        assertEquals(4, card.children.size)
        assertTrue(card.children[0] is MarkdownBlockType.Header)
        assertTrue(card.children[1] is MarkdownBlockType.GroupBlock)
        assertTrue(card.children[2] is MarkdownBlockType.DividerBlock)
        assertTrue(card.children[3] is MarkdownBlockType.Header)

        // The grid should have 4 single-line neutralCard children
        val grid = card.children[1] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Layout.Grid, grid.layout)
        assertEquals(4, grid.children.size)

        for (child in grid.children) {
            assertTrue(child is MarkdownBlockType.GroupBlock)
            val neutralCard = child as MarkdownBlockType.GroupBlock
            assertEquals(MarkdownGroup.Style.NeutralCard, neutralCard.style)
            // Each neutralCard should contain 2 elements: Header and Paragraph
            assertEquals(2, neutralCard.children.size)
            assertTrue(neutralCard.children[0] is MarkdownBlockType.Header)
            assertTrue(neutralCard.children[1] is MarkdownBlockType.Paragraph)
        }
    }

    @Test
    fun testTodoMetricsAndInterpolation() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "tasks" to MarkdownVariable.ArrayVal(
                listOf(
                    MarkdownVariable.ObjectVal(
                        mapOf(
                            "id" to MarkdownVariable.StringVal("task-1"),
                            "title" to MarkdownVariable.StringVal("Task 1"),
                            "isCompleted" to MarkdownVariable.BoolVal(false)
                        )
                    ),
                    MarkdownVariable.ObjectVal(
                        mapOf(
                            "id" to MarkdownVariable.StringVal("task-2"),
                            "title" to MarkdownVariable.StringVal("Task 2"),
                            "isCompleted" to MarkdownVariable.BoolVal(false)
                        )
                    ),
                    MarkdownVariable.ObjectVal(
                        mapOf(
                            "id" to MarkdownVariable.StringVal("task-3"),
                            "title" to MarkdownVariable.StringVal("Task 3"),
                            "isCompleted" to MarkdownVariable.BoolVal(false)
                        )
                    )
                )
            ),
            "totalTasks" to MarkdownVariable.StringVal("tasks.count"),
            "completedTasks" to MarkdownVariable.StringVal("tasks.completedCount"),
            "pendingTasks" to MarkdownVariable.StringVal("tasks.pendingCount"),
            "completionPercent" to MarkdownVariable.StringVal("totalTasks > 0 ? round((completedTasks * 100) / totalTasks) : 0")
        )

        // Initial metrics
        assertEquals("3", resolveInterpolation("{{ totalTasks }}", state))
        assertEquals("0", resolveInterpolation("{{ completedTasks }}", state))
        assertEquals("3", resolveInterpolation("{{ pendingTasks }}", state))
        assertEquals("0", resolveInterpolation("{{ completionPercent }}", state))
        assertEquals("0 / 3 Tasks Done", resolveInterpolation("{{ completedTasks }} / {{ totalTasks }} Tasks Done", state))

        // Toggle task-1 to completed
        val handled = MarkdownArrayActionEngine.updatePath("tasks[task-1].isCompleted", null, toggle = true, state = state)
        assertTrue(handled)

        assertEquals("3", resolveInterpolation("{{ totalTasks }}", state))
        assertEquals("1", resolveInterpolation("{{ completedTasks }}", state))
        assertEquals("2", resolveInterpolation("{{ pendingTasks }}", state))
        assertEquals("33", resolveInterpolation("{{ completionPercent }}", state))
        assertEquals("1 / 3 Tasks Done", resolveInterpolation("{{ completedTasks }} / {{ totalTasks }} Tasks Done", state))

        // Toggle task-2 to completed
        MarkdownArrayActionEngine.updatePath("tasks[task-2].isCompleted", null, toggle = true, state = state)
        assertEquals("2", resolveInterpolation("{{ completedTasks }}", state))
        assertEquals("1", resolveInterpolation("{{ pendingTasks }}", state))
        assertEquals("67", resolveInterpolation("{{ completionPercent }}", state))

        // Toggle task-3 to completed
        MarkdownArrayActionEngine.updatePath("tasks[task-3].isCompleted", null, toggle = true, state = state)
        assertEquals("3", resolveInterpolation("{{ completedTasks }}", state))
        assertEquals("0", resolveInterpolation("{{ pendingTasks }}", state))
        assertEquals("100", resolveInterpolation("{{ completionPercent }}", state))
    }

    @Test
    fun testActionParsingAndExecution() {
        val trigger = MarkdownAction.Trigger.parse("<action:insert: tasks = { id: UUID(), title: newTaskTitle, isCompleted: false }; set: newTaskTitle = \"\">")
        assertNotNull(trigger)
        assertTrue(trigger is MarkdownAction.Trigger.Composite)
        val composite = trigger as MarkdownAction.Trigger.Composite
        assertEquals(2, composite.triggers.size)
        assertTrue(composite.triggers[0] is MarkdownAction.Trigger.InsertItem)
        assertTrue(composite.triggers[1] is MarkdownAction.Trigger.Set)

        val deleteTrigger = MarkdownAction.Trigger.parse("<action:delete:tasks[task-1]>")
        assertNotNull(deleteTrigger)
        assertTrue(deleteTrigger is MarkdownAction.Trigger.RemoveItem)
        val remove = deleteTrigger as MarkdownAction.Trigger.RemoveItem
        assertEquals("tasks", remove.arrayKey)
        assertEquals("task-1", remove.match)
    }

    @Test
    fun testDisabledEmptyRuleEvaluation() {
        val expr = com.amdui.parser.MarkdownRuleExprParser.parse("empty(newTaskTitle)")
        assertNotNull(expr)

        val emptyState = mapOf("newTaskTitle" to com.amdui.entity.MarkdownVariable.StringVal(""))
        assertTrue(expr.evaluate(emptyState))

        val filledState = mapOf("newTaskTitle" to com.amdui.entity.MarkdownVariable.StringVal("Buy groceries"))
        assertFalse(expr.evaluate(filledState))
    }

    @Test
    fun testFullTodoDocumentParsing() {
        val resource = requireNotNull(javaClass.classLoader?.getResource("mdui/Todo.mdui")) {
            "mdui/Todo.mdui not found in test resources"
        }
        val md = resource.readText()
        val (parser, blocks) = parseToBlocks(md)

        // Verify initial variables loaded
        assertTrue(parser.parsedRecords.containsKey("tasks"))
        assertEquals(3, parser.parsedRecords["tasks"]?.size)

        // Verify top-level blocks
        assertTrue(blocks.isNotEmpty())
        val headers = blocks.filterIsInstance<MarkdownBlockType.Header>()
        assertTrue(headers.any { it.text.contains("Sprint Task Tracker") })
        assertTrue(headers.any { it.text.contains("Tasks") })
        assertTrue(headers.any { it.text.contains("Add New Task") })

        // Find the card containing tasks with loop expanded
        val taskCard = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull {
            it.attributes["if"]?.contains("totalTasks") == true
        }
        assertNotNull("Task card with totalTasks > 0 condition should exist", taskCard)
        assertEquals(MarkdownGroup.Style.Card, taskCard?.style)

        // The card should have children from the loop expansion
        val rows = taskCard?.children?.filterIsInstance<MarkdownBlockType.GroupBlock>()?.filter {
            it.layout == MarkdownGroup.Layout.Row
        } ?: emptyList()
        assertEquals(3, rows.size)

        // Each row should contain an input block (toggle) and an action block (delete)
        for (row in rows) {
            val input = row.children.filterIsInstance<MarkdownBlockType.InputBlock>().firstOrNull()
            assertNotNull("Each task row must have an input toggle", input)
            assertTrue(input!!.input.id.startsWith("tasks["))

            val action = row.children.filterIsInstance<MarkdownBlockType.ActionBlock>().firstOrNull()
            assertNotNull("Each task row must have a delete action", action)
            assertTrue(action!!.action.trigger is MarkdownAction.Trigger.RemoveItem)
        }

        // Find Add New Task card+row
        val addCard = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().lastOrNull {
            it.layout == MarkdownGroup.Layout.Row && it.style == MarkdownGroup.Style.Card
        }
        assertNotNull("Add task card+row should exist", addCard)
        val newTaskInput = addCard?.children?.filterIsInstance<MarkdownBlockType.InputBlock>()?.firstOrNull()
        assertNotNull(newTaskInput)
        assertEquals("newTaskTitle", newTaskInput?.input?.id)

        val addTaskBtn = addCard?.children?.filterIsInstance<MarkdownBlockType.ActionBlock>()?.firstOrNull()
        assertNotNull(addTaskBtn)
        assertTrue(addTaskBtn!!.action.trigger is MarkdownAction.Trigger.Composite)
    }
}

