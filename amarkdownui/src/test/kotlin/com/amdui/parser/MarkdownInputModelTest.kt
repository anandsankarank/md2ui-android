package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownInputModelTest {

    private fun parseInputs(markdown: String): List<MarkdownInput> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return MarkdownFormValidator.collectInputs(accumulator.getResult())
    }

    // MARK: - InputType String Mapping

    @Test
    fun testInputTypeFromStringMapping() {
        assertEquals(MarkdownInput.InputType.Email, MarkdownInput.InputType.fromString("email"))
        assertEquals(MarkdownInput.InputType.Password, MarkdownInput.InputType.fromString("password"))
        assertEquals(MarkdownInput.InputType.Number, MarkdownInput.InputType.fromString("number"))
        assertEquals(MarkdownInput.InputType.Toggle, MarkdownInput.InputType.fromString("toggle"))
        assertEquals(MarkdownInput.InputType.Toggle, MarkdownInput.InputType.fromString("switch"))
        assertEquals(MarkdownInput.InputType.Slider, MarkdownInput.InputType.fromString("slider"))
        assertEquals(MarkdownInput.InputType.DatePicker, MarkdownInput.InputType.fromString("date"))
        assertEquals(MarkdownInput.InputType.DatePicker, MarkdownInput.InputType.fromString("datepicker"))
        assertEquals(MarkdownInput.InputType.SingleSelection, MarkdownInput.InputType.fromString("singleselection"))
        assertEquals(MarkdownInput.InputType.SingleSelection, MarkdownInput.InputType.fromString("radio"))
        assertEquals(MarkdownInput.InputType.Selections, MarkdownInput.InputType.fromString("selections"))
        assertEquals(MarkdownInput.InputType.Selections, MarkdownInput.InputType.fromString("checkbox"))
        assertEquals(MarkdownInput.InputType.Selections, MarkdownInput.InputType.fromString("multi"))
        assertEquals(MarkdownInput.InputType.TextArea, MarkdownInput.InputType.fromString("textarea"))
        assertEquals(MarkdownInput.InputType.TextArea, MarkdownInput.InputType.fromString("multiline"))
        assertEquals(MarkdownInput.InputType.Segmented, MarkdownInput.InputType.fromString("segmented"))
        assertEquals(MarkdownInput.InputType.Progress, MarkdownInput.InputType.fromString("progress"))
        assertEquals(MarkdownInput.InputType.SearchablePicker, MarkdownInput.InputType.fromString("searchablepicker"))
        assertEquals(MarkdownInput.InputType.SearchablePicker, MarkdownInput.InputType.fromString("picker"))
        assertEquals(MarkdownInput.InputType.SearchablePicker, MarkdownInput.InputType.fromString("select"))
        assertEquals(MarkdownInput.InputType.Text, MarkdownInput.InputType.fromString("unknown_custom_type"))
    }

    // MARK: - Single Line Shorthand Declarations

    @Test
    fun testSingleLineInputParsing() {
        val md = """
            ??? workEmail "Work Email" email required placeholder="you@company.com"
            ??? volume "Volume" slider min=0 max=100 step=5 default=50
            ??? agree "Accept terms" toggle default=false required
            ??? shipSpeed "Shipping Speed" segmented options:[Standard, Priority, Express]
        """.trimIndent()

        val inputs = parseInputs(md)
        assertEquals(4, inputs.size)

        // Email input
        val email = inputs[0]
        assertEquals("workEmail", email.id)
        assertEquals(MarkdownInput.InputType.Email, email.type)
        assertEquals("Work Email", email.label)
        assertEquals("you@company.com", email.placeholder)
        assertTrue(email.isRequired)

        // Slider input
        val volume = inputs[1]
        assertEquals("volume", volume.id)
        assertEquals(MarkdownInput.InputType.Slider, volume.type)
        assertEquals(0.0, volume.min ?: 0.0, 0.001)
        assertEquals(100.0, volume.max ?: 0.0, 0.001)
        assertEquals(5.0, volume.step ?: 0.0, 0.001)
        assertEquals(50.0, volume.defaultValue?.asNumber() ?: 0.0, 0.001)

        // Toggle input
        val agree = inputs[2]
        assertEquals("agree", agree.id)
        assertEquals(MarkdownInput.InputType.Toggle, agree.type)
        assertEquals(false, agree.defaultValue?.asBoolean())
        assertTrue(agree.isRequired)

        // Segmented options
        val ship = inputs[3]
        assertEquals("shipSpeed", ship.id)
        assertEquals(MarkdownInput.InputType.Segmented, ship.type)
        assertEquals(3, ship.options.size)
        assertEquals("Standard", ship.options[0].id)
        assertEquals("Priority", ship.options[1].id)
        assertEquals("Express", ship.options[2].id)
    }

    // MARK: - Multi-Line Input Declarations

    @Test
    fun testMultiLineInputWithBodyOptionsAndNotes() {
        val md = """
            ??? deliveryMethod
            typeOf: singleselection
            group: shippingOption
            label: Delivery Options
            notes: >>> shippingInfoPanel
            - ground: Standard Ground (3-5 days)
            - express: Express Air (1-2 days)
            - sameday: Same-Day Priority
            ???
        """.trimIndent()

        val inputs = parseInputs(md)
        assertEquals(1, inputs.size)

        val delivery = inputs[0]
        assertEquals("deliveryMethod", delivery.id)
        assertEquals("shippingOption", delivery.inputId) // group: overrides inputId
        assertEquals(MarkdownInput.InputType.SingleSelection, delivery.type)
        assertEquals("Delivery Options", delivery.label)
        assertEquals("shippingInfoPanel", delivery.notesPanelId)
        assertEquals(3, delivery.options.size)
        assertEquals("ground", delivery.options[0].id)
        assertEquals("Standard Ground (3-5 days)", delivery.options[0].label)
        assertEquals("express", delivery.options[1].id)
        assertEquals("sameday", delivery.options[2].id)
    }
}
