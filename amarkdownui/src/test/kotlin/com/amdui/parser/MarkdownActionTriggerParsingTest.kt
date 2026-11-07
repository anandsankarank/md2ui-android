package com.amdui.parser

import com.amdui.entity.MarkdownAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownActionTriggerParsingTest {

    @Test
    fun testParseInsertAndPushTriggers() {
        val insertStr = "insert: tasks = { id: UUID(), title: newTaskTitle, isCompleted: false }"
        val insertTrigger = MarkdownAction.Trigger.parse(insertStr)
        assertNotNull(insertTrigger)
        assertTrue(insertTrigger is MarkdownAction.Trigger.InsertItem)
        val insert = insertTrigger as MarkdownAction.Trigger.InsertItem
        assertEquals("tasks", insert.arrayKey)
        assertEquals("{ id: UUID(), title: newTaskTitle, isCompleted: false }", insert.payload)

        val pushStr = "push: tags = \"Kotlin\""
        val pushTrigger = MarkdownAction.Trigger.parse(pushStr)
        assertNotNull(pushTrigger)
        assertTrue(pushTrigger is MarkdownAction.Trigger.InsertItem)
        val push = pushTrigger as MarkdownAction.Trigger.InsertItem
        assertEquals("tags", push.arrayKey)
        assertEquals("\"Kotlin\"", push.payload)
    }

    @Test
    fun testParseRemoveAndDeleteTriggers() {
        val removeBracket = "remove: tasks[task1]"
        val removeTrigger = MarkdownAction.Trigger.parse(removeBracket)
        assertNotNull(removeTrigger)
        assertTrue(removeTrigger is MarkdownAction.Trigger.RemoveItem)
        val rem1 = removeTrigger as MarkdownAction.Trigger.RemoveItem
        assertEquals("tasks", rem1.arrayKey)
        assertEquals("task1", rem1.match)

        val deleteBracket = "delete: tasks[0]"
        val deleteTrigger = MarkdownAction.Trigger.parse(deleteBracket)
        assertNotNull(deleteTrigger)
        assertTrue(deleteTrigger is MarkdownAction.Trigger.RemoveItem)
        val del1 = deleteTrigger as MarkdownAction.Trigger.RemoveItem
        assertEquals("tasks", del1.arrayKey)
        assertEquals("0", del1.match)

        val removeEq = "remove: tags = Android"
        val removeEqTrigger = MarkdownAction.Trigger.parse(removeEq)
        assertNotNull(removeEqTrigger)
        assertTrue(removeEqTrigger is MarkdownAction.Trigger.RemoveItem)
        val rem2 = removeEqTrigger as MarkdownAction.Trigger.RemoveItem
        assertEquals("tags", rem2.arrayKey)
        assertEquals("Android", rem2.match)
    }

    @Test
    fun testParseChainedTriggersSeparatedBySemicolon() {
        val chained = "insert: tasks = { id: UUID(), title: newTaskTitle, isCompleted: false }; set: newTaskTitle = \"\""
        val trigger = MarkdownAction.Trigger.parse(chained)
        assertNotNull(trigger)
        assertTrue(trigger is MarkdownAction.Trigger.Composite)
        val composite = trigger as MarkdownAction.Trigger.Composite
        assertEquals(2, composite.triggers.size)

        assertTrue(composite.triggers[0] is MarkdownAction.Trigger.InsertItem)
        val ins = composite.triggers[0] as MarkdownAction.Trigger.InsertItem
        assertEquals("tasks", ins.arrayKey)

        assertTrue(composite.triggers[1] is MarkdownAction.Trigger.Set)
        val setT = composite.triggers[1] as MarkdownAction.Trigger.Set
        assertEquals("newTaskTitle", setT.key)
        assertEquals("\"\"", setT.value)
    }

    @Test
    fun testParseAngleBracketedTriggers() {
        val bracketed = "<insert: tasks = { id: UUID(), title: newTaskTitle, isCompleted: false }; set: newTaskTitle = \"\">"
        val trigger = MarkdownAction.Trigger.parse(bracketed)
        assertNotNull(trigger)
        assertTrue(trigger is MarkdownAction.Trigger.Composite)
        val composite = trigger as MarkdownAction.Trigger.Composite
        assertEquals(2, composite.triggers.size)
        assertTrue(composite.triggers[0] is MarkdownAction.Trigger.InsertItem)
        assertTrue(composite.triggers[1] is MarkdownAction.Trigger.Set)
    }

    @Test
    fun testParseSubmitTriggers() {
        val submitWithArgs = "submit:myForm(fieldA, fieldB, fieldC)"
        val t1 = MarkdownAction.Trigger.parse(submitWithArgs)
        assertNotNull(t1)
        assertTrue(t1 is MarkdownAction.Trigger.Submit)
        val sub1 = t1 as MarkdownAction.Trigger.Submit
        assertEquals("myForm", sub1.formId)
        assertEquals(listOf("fieldA", "fieldB", "fieldC"), sub1.arguments)

        val submitNoArgs = "submit:orderForm"
        val t2 = MarkdownAction.Trigger.parse(submitNoArgs)
        assertNotNull(t2)
        assertTrue(t2 is MarkdownAction.Trigger.Submit)
        val sub2 = t2 as MarkdownAction.Trigger.Submit
        assertEquals("orderForm", sub2.formId)
        assertTrue(sub2.arguments.isEmpty())
    }

    @Test
    fun testParseStateAndPanelTriggers() {
        val setTrig = MarkdownAction.Trigger.parse("set: count = count + 1")
        assertNotNull(setTrig)
        assertTrue(setTrig is MarkdownAction.Trigger.Set)
        val s = setTrig as MarkdownAction.Trigger.Set
        assertEquals("count", s.key)
        assertEquals("count + 1", s.value)

        val toggleTrig = MarkdownAction.Trigger.parse("toggle: isDarkMode")
        assertNotNull(toggleTrig)
        assertTrue(toggleTrig is MarkdownAction.Trigger.Toggle)
        assertEquals("isDarkMode", (toggleTrig as MarkdownAction.Trigger.Toggle).key)

        val clearTrig = MarkdownAction.Trigger.parse("clear: searchQuery")
        assertNotNull(clearTrig)
        assertTrue(clearTrig is MarkdownAction.Trigger.Clear)
        assertEquals("searchQuery", (clearTrig as MarkdownAction.Trigger.Clear).key)

        val panelTrig = MarkdownAction.Trigger.parse("open-panel: /termsSheet")
        assertNotNull(panelTrig)
        assertTrue(panelTrig is MarkdownAction.Trigger.OpenPanel)
        assertEquals("termsSheet", (panelTrig as MarkdownAction.Trigger.OpenPanel).panelId)

        val dismissTrig = MarkdownAction.Trigger.parse("dismiss")
        assertEquals(MarkdownAction.Trigger.Dismiss, dismissTrig)
    }
}

