package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownMediaKind
import com.amdui.entity.MarkdownVariable
import com.amdui.ui.applyFormat
import com.amdui.ui.resolveInterpolation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrossPlatformParityTest {

    private fun parseToBlocks(markdown: String): Pair<MarkdownSAXParser, List<MarkdownBlockType>> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return Pair(parser, accumulator.getResult())
    }

    // 1. Code Block Shielding (Pri 2)
    @Test
    fun testCodeBlockShielding() {
        val md = """
            # Code Sample
            ```markdown
            ::: card
            ### Not A Card
            [Click](action:navigate)
            :::
            ```
            ::: card
            ### Real Card
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.Header)

        // Second block must be CodeBlock containing raw directive text, NOT parsed as a GroupBlock
        assertTrue(blocks[1] is MarkdownBlockType.CodeBlock)
        val codeBlock = blocks[1] as MarkdownBlockType.CodeBlock
        assertTrue(codeBlock.code.contains("::: card"))
        assertTrue(codeBlock.code.contains("[Click](action:navigate)"))

        // Third block must be the real card group
        assertTrue(blocks[2] is MarkdownBlockType.GroupBlock)
        val group = blocks[2] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Card, group.style)
    }

    // 2. Table Cell Pipe Escaping
    @Test
    fun testTableEscapedPipesAndCodeSpans() {
        val md = """
            | Function | Description | Example |
            | :--- | :--- | :--- |
            | `split \| join` | Escaped pipe \| inside | Result \| 1 |
            | Normal | Value | {{ price \| currency }} |
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val table = blocks.filterIsInstance<MarkdownBlockType.TableBlock>().firstOrNull()
        assertNotNull(table)
        assertEquals(3, table!!.headers.size)
        assertEquals("Function", table.headers[0])
        assertEquals("Description", table.headers[1])
        assertEquals("Example", table.headers[2])

        assertEquals(2, table.rows.size)
        // Row 1: Escaped pipes must not split into extra columns
        assertEquals(3, table.rows[0].size)
        assertTrue(table.rows[0][0].contains("split | join"))
        assertTrue(table.rows[0][1].contains("Escaped pipe | inside"))
        assertTrue(table.rows[0][2].contains("Result | 1"))

        // Row 2: {{ price | currency }} pipe must not split column
        assertEquals(3, table.rows[1].size)
        assertTrue(table.rows[1][2].contains("{{ price | currency }}"))
    }

    // 3. Rule Definition Handler & MarkdownFormValidator
    @Test
    fun testRuleDefinitionParsingAndValidation() {
        val md = """
            /// email: !email -> "Email is required"
            /// email: !email~="^[^@\s]+@[^@\s]+\.[^@\s]+$" -> "Invalid email format"
            /// age: age < 18 -> "Must be at least 18"

            ??? email: text "Email"
            ??? age: number "Age"
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        assertEquals(3, parser.rules.size)
        assertEquals("email", parser.rules[0].field)
        assertEquals("Email is required", parser.rules[0].errorMessage)

        assertEquals("email", parser.rules[1].field)
        assertEquals("Invalid email format", parser.rules[1].errorMessage)

        assertEquals("age", parser.rules[2].field)
        assertEquals("Must be at least 18", parser.rules[2].errorMessage)

        // Validation test
        val inputs = MarkdownFormValidator.collectInputs(blocks)
        assertEquals(2, inputs.size)

        // Empty email should fail "Email is required"
        val state1 = mapOf(
            "email" to MarkdownVariable.StringVal(""),
            "age" to MarkdownVariable.NumberVal(20.0)
        )
        val errors1 = MarkdownFormValidator.validate(emptyList(), state1, inputs, parser.rules)
        assertTrue(errors1.containsKey("email"))
        assertEquals("Email is required", errors1["email"])

        // Invalid email should fail "Invalid email format"
        val state2 = mapOf(
            "email" to MarkdownVariable.StringVal("invalid-email"),
            "age" to MarkdownVariable.NumberVal(20.0)
        )
        val errors2 = MarkdownFormValidator.validate(emptyList(), state2, inputs, parser.rules)
        assertTrue(errors2.containsKey("email"))
        assertEquals("Invalid email format", errors2["email"])

        // Age under 18 should fail
        val state3 = mapOf(
            "email" to MarkdownVariable.StringVal("test@example.com"),
            "age" to MarkdownVariable.NumberVal(16.0)
        )
        val errors3 = MarkdownFormValidator.validate(emptyList(), state3, inputs, parser.rules)
        assertFalse(errors3.containsKey("email"))
        assertTrue(errors3.containsKey("age"))
        assertEquals("Must be at least 18", errors3["age"])

        // Valid values pass with no errors
        val stateValid = mapOf(
            "email" to MarkdownVariable.StringVal("test@example.com"),
            "age" to MarkdownVariable.NumberVal(25.0)
        )
        val errorsValid = MarkdownFormValidator.validate(emptyList(), stateValid, inputs, parser.rules)
        assertTrue(errorsValid.isEmpty())
    }

    // 4. Format Filters Parity
    @Test
    fun testFormatFilters() {
        // Currency default and custom symbol
        val curDefault = applyFormat("currency", "24.5", 24.5, null)
        assertEquals("$24.50", curDefault)

        val curEuro = applyFormat("currency:€", "24.5", 24.5, null)
        assertEquals("€24.50", curEuro)

        val curPound = applyFormat("currency:£", "19.99", 19.99, null)
        assertEquals("£19.99", curPound)

        // Number and Decimal
        val num1 = applyFormat("number", "1234567.89", 1234567.89, null)
        assertEquals("1,234,567.89", num1)

        val num2 = applyFormat("number", "1000", 1000.0, null)
        assertEquals("1,000", num2)

        // Percent
        val pct = applyFormat("percent", "0.245", 0.245, null)
        assertEquals("24.5%", pct)

        // List
        val arr = MarkdownVariable.ArrayVal(listOf(
            MarkdownVariable.StringVal("Alpha"),
            MarkdownVariable.StringVal("Beta"),
            MarkdownVariable.StringVal("Gamma")
        ))
        val listResult = applyFormat("list", "", null, arr)
        assertEquals("Alpha, Beta, Gamma", listResult)

        // Date with custom format
        val dateResult = applyFormat("date:yyyy/MM/dd", "2026-11-07", null, null)
        assertEquals("2026/11/07", dateResult)

        // Phone mask
        val phoneResult = applyFormat("phone", "1234567890", null, null)
        assertEquals("(123) 456-7890", phoneResult)

        // Relative time
        val pastMs = System.currentTimeMillis() - 120_000 // 2 minutes ago
        val relResult = applyFormat("relativetime", "", null, MarkdownVariable.NumberVal(pastMs.toDouble()))
        assertEquals("2m ago", relResult)

        // Interpolation integration
        val vars = mapOf(
            "subtotal" to MarkdownVariable.NumberVal(99.9),
            "items" to arr
        )
        val interp1 = resolveInterpolation("Subtotal: {{subtotal | currency:€}}", vars)
        assertEquals("Subtotal: €99.90", interp1)

        val interp2 = resolveInterpolation("Tags: {{items | list}}", vars)
        assertEquals("Tags: Alpha, Beta, Gamma", interp2)
    }

    // 5. Media Container Block (:::)
    @Test
    fun testMediaContainerBlocks() {
        val md = """
            ::: video (src: "https://example.com/video.mp4" autoplay: true)
            :::
            ::: audio (src: "https://example.com/audio.mp3")
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.MediaBlock)
        val video = (blocks[0] as MarkdownBlockType.MediaBlock).media
        assertEquals(MarkdownMediaKind.Video, video.kind)
        assertEquals("https://example.com/video.mp4", video.url)
        assertEquals(true, video.autoplay)

        assertTrue(blocks[1] is MarkdownBlockType.MediaBlock)
        val audio = (blocks[1] as MarkdownBlockType.MediaBlock).media
        assertEquals(MarkdownMediaKind.Audio, audio.kind)
        assertEquals("https://example.com/audio.mp3", audio.url)
    }

    // 6. Loop Canonical ${"$"}loop Variables
    @Test
    fun testLoopCanonicalVariables() {
        val md = """
            @items([
              {"name": "First"},
              {"name": "Second"}
            ])

            ~~~ items as item
            ### Item {{item.name}} Index: {{${"$"}loop.index}} First: {{${"$"}loop.isFirst}}
            ~~~
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        // Two headers produced by loop expansion
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.Header)
        val h1 = blocks[0] as MarkdownBlockType.Header
        assertEquals("Item First Index: 0 First: true", h1.text)

        assertTrue(blocks[1] is MarkdownBlockType.Header)
        val h2 = blocks[1] as MarkdownBlockType.Header
        assertEquals("Item Second Index: 1 First: false", h2.text)
    }

    // 7. Footnote Registration & Document Flow Exclusion
    @Test
    fun testFootnoteRegistration() {
        val md = """
            Here is a statement with a footnote[^fn1].

            [^fn1]: This is the detailed explanation for footnote 1.
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        assertEquals(1, blocks.size)
        assertTrue(blocks[0] is MarkdownBlockType.Paragraph)
        assertEquals("This is the detailed explanation for footnote 1.", parser.footnoteDefinitions["fn1"])
    }

    // 8. Skeleton Container Archetype Parsing
    @Test
    fun testSkeletonContainers() {
        val md = """
            ::: skeleton
            Content being loaded
            :::

            ::: card+skeleton
            Card content loading
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertEquals(2, blocks.size)
        val b0 = blocks[0] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Skeleton, b0.style)

        val b1 = blocks[1] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Skeleton, b1.style)
        assertEquals("true", b1.attributes["skeleton"])
    }

    // 9. Input Types: Segmented, Progress, SearchablePicker
    @Test
    fun testExtendedInputTypes() {
        val md = """
            ??? viewMode: segmented "View" options:[list, grid]

            ??? rating: progress "Rating" min=1 max=5 step=1

            ??? country: searchablepicker "Country" options:[us, ca]
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertEquals(3, blocks.size)

        val input0 = (blocks[0] as MarkdownBlockType.InputBlock).input
        assertEquals(com.amdui.entity.MarkdownInput.InputType.Segmented, input0.type)
        assertEquals(2, input0.options.size)

        val input1 = (blocks[1] as MarkdownBlockType.InputBlock).input
        assertEquals(com.amdui.entity.MarkdownInput.InputType.Progress, input1.type)
        assertEquals(1.0, input1.min)
        assertEquals(5.0, input1.max)

        val input2 = (blocks[2] as MarkdownBlockType.InputBlock).input
        assertEquals(com.amdui.entity.MarkdownInput.InputType.SearchablePicker, input2.type)
        assertEquals(2, input2.options.size)
    }

    @Test
    fun testExtendedInputTypesMultiLine() {
        val md = """
            ??? billingCycle
            typeOf: segmented
            label: Billing Cycle
            options: Monthly, Annually, Lifetime
            default: Monthly
            ---
            Save 20% on annual billing.
            ???

            ??? country
            typeOf: searchablepicker
            label: Country
            - us: United States
            - ca: Canada
            ???
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertEquals(2, blocks.size)

        val input0 = (blocks[0] as MarkdownBlockType.InputBlock).input
        assertEquals(com.amdui.entity.MarkdownInput.InputType.Segmented, input0.type)
        assertEquals("Billing Cycle", input0.label)
        assertEquals(3, input0.options.size)
        assertEquals("Save 20% on annual billing.", input0.helperNotes)

        val input1 = (blocks[1] as MarkdownBlockType.InputBlock).input
        assertEquals(com.amdui.entity.MarkdownInput.InputType.SearchablePicker, input1.type)
        assertEquals("Country", input1.label)
        assertEquals(2, input1.options.size)
        assertEquals("United States", input1.options[0].label)
    }

    // 10. ActionSheet Panel DisplayMode
    @Test
    fun testActionSheetPanelDisplayMode() {
        val md = """
            >>> actionsMenu
            title: Select Action
            displayMode: actionSheet
            ---
            [Delete Item](action:delete) destructive=true
            [Archive](action:archive)
            >>>
        """.trimIndent()

        val (parser, _) = parseToBlocks(md)
        val panel = parser.panelDefinitions["actionsMenu"]
        assertNotNull(panel)
        assertEquals("Select Action", panel!!.title)
        assertEquals("actionsheet", panel.displayMode.lowercase())
    }
}
