package com.amdui.parser

import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class MarkdownArrayActionEngineTest {

    // MARK: - Dynamic Payload Evaluation

    @Test
    fun testEvaluateDynamicPayloadWithUUIDAndVariables() {
        val state = mapOf(
            "newTaskTitle" to MarkdownVariable.StringVal("Write Android Tests"),
            "defaultPriority" to MarkdownVariable.NumberVal(1.0)
        )

        val payload = "{ id: UUID(), title: newTaskTitle, isCompleted: false, priority: defaultPriority }"
        val result = MarkdownArrayActionEngine.evaluatePayload(payload, state)

        assertTrue(result is MarkdownVariable.ObjectVal)
        val props = (result as MarkdownVariable.ObjectVal).properties

        // UUID() verification
        val uuidStr = props["id"]?.asString() ?: ""
        assertTrue(uuidStr.isNotEmpty())
        assertNotNull(UUID.fromString(uuidStr))

        // State variable resolution
        assertEquals("Write Android Tests", props["title"]?.asString())

        // Boolean resolution
        assertEquals(false, props["isCompleted"]?.asBoolean())

        // Number resolution
        assertEquals(1.0, props["priority"]?.asNumber() ?: 0.0, 0.001)
    }

    @Test
    fun testEvaluateNowFunctionProducesISO8601Date() {
        val payload = "{ id: UUID(), timestamp: now() }"
        val result = MarkdownArrayActionEngine.evaluatePayload(payload, emptyMap())

        assertTrue(result is MarkdownVariable.ObjectVal)
        val props = (result as MarkdownVariable.ObjectVal).properties
        val ts = props["timestamp"]?.asString() ?: ""
        assertTrue(ts.matches(Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}Z$""")))
    }

    @Test
    fun testEvaluateArrayAndPrimitivePayloads() {
        val state = mapOf("hero" to MarkdownVariable.StringVal("Batman"))

        val prim = MarkdownArrayActionEngine.evaluatePayload("hero", state)
        assertEquals("Batman", prim.asString())

        val quoted = MarkdownArrayActionEngine.evaluatePayload("\"Hello \${hero}\"", state)
        assertEquals("Hello Batman", quoted.asString())

        val arrPayload = "[ \"Apple\", \"Banana\", hero ]"
        val arr = MarkdownArrayActionEngine.evaluatePayload(arrPayload, state)
        assertTrue(arr is MarkdownVariable.ArrayVal)
        val items = (arr as MarkdownVariable.ArrayVal).items
        assertEquals(3, items.size)
        assertEquals("Apple", items[0].asString())
        assertEquals("Banana", items[1].asString())
        assertEquals("Batman", items[2].asString())
    }

    // MARK: - Insert Item Mutations

    @Test
    fun testInsertItemMutation() {
        val state = mutableMapOf<String, MarkdownVariable>()

        // Insert into uninitialized state creates array
        MarkdownArrayActionEngine.insertItem(
            into = "tasks",
            payload = "{ id: UUID(), title: \"First Task\", isCompleted: false }",
            state = state
        )

        val arr1 = state["tasks"] as? MarkdownVariable.ArrayVal
        assertNotNull(arr1)
        assertEquals(1, arr1!!.items.size)
        val firstObj = arr1.items[0] as MarkdownVariable.ObjectVal
        assertEquals("First Task", firstObj.properties["title"]?.asString())

        // Insert second task
        MarkdownArrayActionEngine.insertItem(
            into = "tasks",
            payload = "{ id: UUID(), title: \"Second Task\", isCompleted: true }",
            state = state
        )

        val arr2 = state["tasks"] as? MarkdownVariable.ArrayVal
        assertEquals(2, arr2!!.items.size)
        val secondObj = arr2.items[1] as MarkdownVariable.ObjectVal
        assertEquals("Second Task", secondObj.properties["title"]?.asString())

        // Empty string payload is rejected
        MarkdownArrayActionEngine.insertItem(into = "tasks", payload = "", state = state)
        assertEquals(2, (state["tasks"] as MarkdownVariable.ArrayVal).items.size)

        // Blank title payload is rejected
        MarkdownArrayActionEngine.insertItem(
            into = "tasks",
            payload = "{ id: UUID(), title: \"   \", isCompleted: false }",
            state = state
        )
        assertEquals(2, (state["tasks"] as MarkdownVariable.ArrayVal).items.size)

        // Variable resolving to empty string title is rejected
        state["emptyTitle"] = MarkdownVariable.StringVal("")
        MarkdownArrayActionEngine.insertItem(
            into = "tasks",
            payload = "{ id: UUID(), title: emptyTitle, isCompleted: false }",
            state = state
        )
        assertEquals(2, (state["tasks"] as MarkdownVariable.ArrayVal).items.size)
    }

    // MARK: - Remove Item Mutations

    @Test
    fun testRemoveItemMutation() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "tasks" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("task-1"), "title" to MarkdownVariable.StringVal("Task 1"))),
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("task-2"), "title" to MarkdownVariable.StringVal("Task 2"))),
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("task-3"), "title" to MarkdownVariable.StringVal("Task 3")))
            )),
            "tags" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.StringVal("Swift"),
                MarkdownVariable.StringVal("Android"),
                MarkdownVariable.StringVal("Kotlin")
            ))
        )

        // Remove by ID
        MarkdownArrayActionEngine.removeItem(from = "tasks", match = "task-2", state = state)
        val remainingTasks = (state["tasks"] as MarkdownVariable.ArrayVal).items
        assertEquals(2, remainingTasks.size)
        assertFalse(remainingTasks.any { (it as MarkdownVariable.ObjectVal).properties["id"]?.asString() == "task-2" })

        // Remove by numeric index ("0" removes the first element)
        MarkdownArrayActionEngine.removeItem(from = "tasks", match = "0", state = state)
        val afterIndexRemove = (state["tasks"] as MarkdownVariable.ArrayVal).items
        assertEquals(1, afterIndexRemove.size)
        assertEquals("task-3", (afterIndexRemove[0] as MarkdownVariable.ObjectVal).properties["id"]?.asString())

        // Remove primitive item
        MarkdownArrayActionEngine.removeItem(from = "tags", match = "Android", state = state)
        val remainingTags = (state["tags"] as MarkdownVariable.ArrayVal).items
        assertEquals(2, remainingTags.size)
        assertEquals(listOf("Swift", "Kotlin"), remainingTags.map { it.asString() })
    }

    // MARK: - Subscript Path Updates and Toggling

    @Test
    fun testUpdatePathAndToggle() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "tasks" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.ObjectVal(mapOf(
                    "id" to MarkdownVariable.StringVal("t1"),
                    "title" to MarkdownVariable.StringVal("Task One"),
                    "isCompleted" to MarkdownVariable.BoolVal(false)
                )),
                MarkdownVariable.ObjectVal(mapOf(
                    "id" to MarkdownVariable.StringVal("t2"),
                    "title" to MarkdownVariable.StringVal("Task Two"),
                    "isCompleted" to MarkdownVariable.BoolVal(true)
                ))
            ))
        )

        // Toggle via ID
        val handledToggle = MarkdownArrayActionEngine.updatePath(key = "tasks[t1].isCompleted", value = null, toggle = true, state = state)
        assertTrue(handledToggle)
        val tasksAfterToggle = (state["tasks"] as MarkdownVariable.ArrayVal).items
        val t1 = tasksAfterToggle[0] as MarkdownVariable.ObjectVal
        assertEquals(true, t1.properties["isCompleted"]?.asBoolean())

        // Set property via ID
        val handledSet = MarkdownArrayActionEngine.updatePath(key = "tasks[t1].title", value = "\"Updated Title\"", toggle = false, state = state)
        assertTrue(handledSet)
        val tasksAfterSet = (state["tasks"] as MarkdownVariable.ArrayVal).items
        val t1Updated = tasksAfterSet[0] as MarkdownVariable.ObjectVal
        assertEquals("Updated Title", t1Updated.properties["title"]?.asString())

        // Set property via index
        val handledIndexSet = MarkdownArrayActionEngine.updatePath(key = "tasks[1].isCompleted", value = "false", toggle = false, state = state)
        assertTrue(handledIndexSet)
        val tasksAfterIndexSet = (state["tasks"] as MarkdownVariable.ArrayVal).items
        val t2 = tasksAfterIndexSet[1] as MarkdownVariable.ObjectVal
        assertEquals(false, t2.properties["isCompleted"]?.asBoolean())
    }

    // MARK: - Subscript Path Resolution

    @Test
    fun testResolvePath() {
        val state = mapOf<String, MarkdownVariable>(
            "tasks" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.ObjectVal(mapOf(
                    "id" to MarkdownVariable.StringVal("t1"),
                    "title" to MarkdownVariable.StringVal("Buy Groceries"),
                    "priority" to MarkdownVariable.NumberVal(2.0)
                ))
            ))
        )

        // Resolve by ID and property
        val titleVal = MarkdownArrayActionEngine.resolvePath("tasks[t1].title", state)
        assertNotNull(titleVal)
        assertEquals("Buy Groceries", titleVal!!.asString())

        // Resolve by index and property
        val prioVal = MarkdownArrayActionEngine.resolvePath("tasks[0].priority", state)
        assertNotNull(prioVal)
        assertEquals(2.0, prioVal!!.asNumber() ?: 0.0, 0.001)

        // Resolve entire item by ID
        val itemVal = MarkdownArrayActionEngine.resolvePath("tasks[t1]", state)
        assertNotNull(itemVal)
        assertTrue(itemVal is MarkdownVariable.ObjectVal)

        // Non-existent path returns null
        assertNull(MarkdownArrayActionEngine.resolvePath("tasks[missing]", state))
        assertNull(MarkdownArrayActionEngine.resolvePath("tasks[0].unknown", state))
    }
}

