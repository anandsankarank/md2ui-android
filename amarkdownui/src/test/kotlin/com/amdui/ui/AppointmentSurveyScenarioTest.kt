package com.amdui.ui

import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownFormValidator
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppointmentSurveyScenarioTest {

    private fun parseToBlocks(markdown: String): Pair<MarkdownSAXParser, List<MarkdownBlockType>> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return Pair(parser, accumulator.getResult())
    }

    private fun loadAppointmentSurveyMarkdown(): String {
        val candidates = listOf(
            File("../sample/src/main/assets/mdui/AppointmentSurvey.mdui"),
            File("sample/src/main/assets/mdui/AppointmentSurvey.mdui"),
            File("packages/android/sample/src/main/assets/mdui/AppointmentSurvey.mdui"),
            File("/Users/anand/Documents/GitHub/MD2UI/packages/android/sample/src/main/assets/mdui/AppointmentSurvey.mdui")
        )
        val file = candidates.firstOrNull { it.exists() }
        requireNotNull(file) { "AppointmentSurvey.mdui not found in search paths" }
        return file.readText()
    }

    private fun findAllActions(blocks: List<MarkdownBlockType>): List<MarkdownAction> {
        val actions = mutableListOf<MarkdownAction>()
        fun scan(blockList: List<MarkdownBlockType>) {
            for (b in blockList) {
                when (b) {
                    is MarkdownBlockType.ActionBlock -> actions.add(b.action)
                    is MarkdownBlockType.GroupBlock -> scan(b.children)
                    else -> {}
                }
            }
        }
        scan(blocks)
        return actions
    }

    @Test
    fun testAppointmentSurveyQuestionLoopAndSubmitButton() {
        val md = loadAppointmentSurveyMarkdown()
        val (parser, blocks) = parseToBlocks(md)

        // Find the outer card
        val outerCard = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(outerCard)

        fun findQuestionCards(list: List<MarkdownBlockType>): List<MarkdownBlockType.GroupBlock> {
            val cards = mutableListOf<MarkdownBlockType.GroupBlock>()
            fun walk(items: List<MarkdownBlockType>) {
                for (item in items) {
                    when (item) {
                        is MarkdownBlockType.GroupBlock -> {
                            if (item.attributes["if"]?.contains("questionIndex") == true) {
                                cards.add(item)
                            }
                            walk(item.children)
                        }
                        is MarkdownBlockType.ConditionalBlock -> {
                            walk(item.trueChildren)
                            walk(item.elseChildren)
                        }
                        else -> {}
                    }
                }
            }
            walk(list)
            return cards
        }

        val questionCards = findQuestionCards(blocks)
        assertEquals(3, questionCards.size)

        // Verify Question 1 has "Next" button (next_1)
        val q1Actions = findAllActions(questionCards[0].children)
        val q1Next = q1Actions.find { it.id == "next_1" }
        assertNotNull("Question 1 should have next_1 action", q1Next)
        assertEquals("Next", q1Next?.label)

        // Verify Question 2 has "Next" button (next_2)
        val q2Actions = findAllActions(questionCards[1].children)
        val q2Next = q2Actions.find { it.id == "next_2" }
        assertNotNull("Question 2 should have next_2 action", q2Next)
        assertEquals("Next", q2Next?.label)

        // Verify Question 3 has "Submit" button (submit_3), NOT "Next" (next_3)
        // Because $loop.isLast is true for the 3rd question in questions loop
        val q3Actions = findAllActions(questionCards[2].children)
        val q3Submit = q3Actions.find { it.id == "submit_3" }
        val q3Next = q3Actions.find { it.id == "next_3" }
        assertNotNull("Question 3 (last step) must have submit_3 button", q3Submit)
        assertEquals(null, q3Next)
        assertEquals("Submit", q3Submit?.label)
        val composite = q3Submit?.trigger as? MarkdownAction.Trigger.Composite
        assertNotNull(composite)
        val hasSetSurveySubmitted = composite!!.triggers.any {
            it is MarkdownAction.Trigger.Set && it.key == "surveySubmitted" && it.value.trim() == "true"
        }
        assertTrue(hasSetSurveySubmitted)
    }

    @Test
    fun testAppointmentSurveyFormValidation() {
        val md = loadAppointmentSurveyMarkdown()
        val (parser, blocks) = parseToBlocks(md)

        val allInputs = MarkdownFormValidator.collectInputs(blocks)
        assertTrue(allInputs.isNotEmpty())

        val variables = parser.variables

        // Test Q1 validation:
        // Choice 1 required: rule: true && empty(choice_1) && empty(other_1) -> "Please select or enter an answer."
        // Rule: choice_1 == 'specialist' && empty(other_1) -> "What kind of specialist?"
        val q1EmptyState = emptyMap<String, MarkdownVariable>()
        val q1EmptyErrors = MarkdownFormValidator.validate(listOf("choice_1", "other_1"), q1EmptyState, allInputs)
        assertTrue("Q1 with nothing selected should fail validation", q1EmptyErrors.isNotEmpty())
        assertEquals("Please select or enter an answer.", q1EmptyErrors["other_1"])

        // Q1 with general physician:
        val q1GeneralState = mapOf(
            "choice_1" to MarkdownVariable.StringVal("General physician"),
            "other_1" to MarkdownVariable.StringVal("")
        )
        val q1GeneralErrors = MarkdownFormValidator.validate(listOf("choice_1", "other_1"), q1GeneralState, allInputs)
        assertTrue("Q1 with general_physician should pass validation", q1GeneralErrors.isEmpty())

        // Q1 with specialist but empty other_1:
        val q1SpecialistEmpty = mapOf(
            "choice_1" to MarkdownVariable.StringVal("Specialist"),
            "other_1" to MarkdownVariable.StringVal("")
        )
        val q1SpecialistEmptyErrors = MarkdownFormValidator.validate(listOf("choice_1", "other_1"), q1SpecialistEmpty, allInputs)
        assertTrue("Q1 specialist without details should fail validation", q1SpecialistEmptyErrors.isNotEmpty())
        assertEquals("What kind of specialist?", q1SpecialistEmptyErrors["other_1"])

        // Q1 with specialist and filled other_1:
        val q1SpecialistFilled = mapOf(
            "choice_1" to MarkdownVariable.StringVal("Specialist"),
            "other_1" to MarkdownVariable.StringVal("Cardiologist")
        )
        val q1SpecialistFilledErrors = MarkdownFormValidator.validate(listOf("choice_1", "other_1"), q1SpecialistFilled, allInputs)
        assertTrue("Q1 specialist with details should pass validation", q1SpecialistFilledErrors.isEmpty())

        // Test Q2 validation:
        // Choice 2 rule: true && !false && empty(choice_2) -> "Please select an answer."
        val q2EmptyState = emptyMap<String, MarkdownVariable>()
        val q2EmptyErrors = MarkdownFormValidator.validate(listOf("choice_2"), q2EmptyState, allInputs)
        assertTrue("Q2 with nothing selected should fail validation", q2EmptyErrors.isNotEmpty())
        assertEquals("Please select an answer.", q2EmptyErrors["choice_2"])

        // Q2 selected:
        val q2FilledState = mapOf("choice_2" to MarkdownVariable.StringVal("Morning"))
        val q2FilledErrors = MarkdownFormValidator.validate(listOf("choice_2"), q2FilledState, allInputs)
        assertTrue("Q2 selected should pass validation", q2FilledErrors.isEmpty())

        // Test Q3 validation:
        // Q3 is not required, empty should succeed
        val q3EmptyState = emptyMap<String, MarkdownVariable>()
        val q3EmptyErrors = MarkdownFormValidator.validate(listOf("other_3"), q3EmptyState, allInputs)
        assertTrue("Q3 not required should pass validation when empty", q3EmptyErrors.isEmpty())
    }
}
