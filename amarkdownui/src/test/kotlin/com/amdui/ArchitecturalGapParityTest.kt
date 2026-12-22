package com.amdui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownRuleExpr
import com.amdui.entity.MarkdownVariable
import com.amdui.parser.MarkdownArithmeticEvaluator
import com.amdui.parser.MarkdownFormValidator
import com.amdui.parser.MarkdownRuleExprParser
import com.amdui.parser.MarkdownSAXParser
import com.amdui.parser.MarkdownUIAccumulator
import com.amdui.ui.executeActionTrigger
import com.amdui.ui.parseInlineMarkdown
import com.amdui.ui.resolveInterpolation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArchitecturalGapParityTest {

    private data class ParsedDoc(
        val blocks: List<MarkdownBlockType>,
        val variables: Map<String, MarkdownVariable>
    )

    private fun parseDoc(md: String): ParsedDoc {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(md)
        return ParsedDoc(accumulator.getResult(), parser.variables.toMap())
    }

    // =========================================================================
    // 1. Comment Handler Priority Inside Fenced Code Blocks
    // =========================================================================

    @Test
    fun `fenced code block preserves slash-slash and html comments inside code`() {
        val md = """
            ```kotlin
            // Single-line comment inside code block
            val x = 42 // inline comment
            <!-- HTML comment inside code block -->
            /* C-style comment inside code block */
            println(x)
            ```
        """.trimIndent()

        val parsed = parseDoc(md)
        assertEquals(1, parsed.blocks.size)
        val codeBlock = parsed.blocks[0] as MarkdownBlockType.CodeBlock
        assertEquals("kotlin", codeBlock.language)
        assertTrue(codeBlock.code.contains("// Single-line comment inside code block"))
        assertTrue(codeBlock.code.contains("val x = 42 // inline comment"))
        assertTrue(codeBlock.code.contains("<!-- HTML comment inside code block -->"))
        assertTrue(codeBlock.code.contains("/* C-style comment inside code block */"))
        assertTrue(codeBlock.code.contains("println(x)"))
    }

    @Test
    fun `single-line html comment preserves trailing text on same line`() {
        val md = """
            <!-- hidden note --> Visible paragraph text after comment
        """.trimIndent()

        val parsed = parseDoc(md)
        assertEquals(1, parsed.blocks.size)
        val para = parsed.blocks[0] as MarkdownBlockType.Paragraph
        assertEquals("Visible paragraph text after comment", para.text)
    }

    // =========================================================================
    // 2. ::: card+skeleton (if: ...) Compound Style Preservation
    // =========================================================================

    @Test
    fun `card+skeleton preserves Card primary style and sets skeleton attribute`() {
        val md = """
            ::: card+skeleton (if: isLoaded)
            ## Loaded Card Title
            Card body content
            :::
        """.trimIndent()

        val parsed = parseDoc(md)
        assertEquals(1, parsed.blocks.size)
        val group = parsed.blocks[0] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Card, group.style)
        assertEquals("true", group.attributes["skeleton"])
        assertEquals("isLoaded", group.attributes["if"])
        assertEquals(2, group.children.size)
    }

    @Test
    fun `sole skeleton style still parses as Style Skeleton`() {
        val md = """
            ::: skeleton
            ## Loading
            :::
        """.trimIndent()

        val parsed = parseDoc(md)
        assertEquals(1, parsed.blocks.size)
        val group = parsed.blocks[0] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Style.Skeleton, group.style)
    }

    // =========================================================================
    // 3. Inline Action Links & Full Arithmetic Evaluation in action:set:
    // =========================================================================

    @Test
    fun `action trigger set evaluates arithmetic, modulo, ternary, and string concatenation`() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "nodes" to MarkdownVariable.NumberVal(2.0),
            "price" to MarkdownVariable.NumberVal(19.5),
            "qty" to MarkdownVariable.NumberVal(3.0),
            "firstName" to MarkdownVariable.StringVal("Ada")
        )

        executeActionTrigger(
            trigger = MarkdownAction.Trigger.Composite(
                listOf(
                    MarkdownAction.Trigger.Set("nodes", "nodes + 1"),
                    MarkdownAction.Trigger.Set("total", "price * qty"),
                    MarkdownAction.Trigger.Set("rem", "nodes % 2"),
                    MarkdownAction.Trigger.Set("tier", "nodes >= 3 ? 'Pro' : 'Free'"),
                    MarkdownAction.Trigger.Set("greeting", "'Hello, ' + firstName")
                )
            ),
            state = state,
            documentInputs = emptyList(),
            documentRules = emptyList(),
            inputErrors = null
        )

        assertEquals(3.0, state["nodes"]?.asNumber() ?: 0.0, 1e-6)
        assertEquals(58.5, state["total"]?.asNumber() ?: 0.0, 1e-6)
        assertEquals(1.0, state["rem"]?.asNumber() ?: 0.0, 1e-6)
        assertEquals("Pro", state["tier"]?.asString())
        assertEquals("Hello, Ada", state["greeting"]?.asString())
    }

    @Test
    fun `arithmetic evaluator supports modulo operator`() {
        val state = mapOf("x" to MarkdownVariable.NumberVal(17.0))
        val res = MarkdownArithmeticEvaluator.evaluate("x % 5", state)
        assertNotNull(res)
        assertEquals(2.0, res!!, 1e-6)
    }

    // =========================================================================
    // 4. Multi-Line @key(...) Parenthesis Depth, ??? Input Default Seeding,
    //    & Single-Line Input Detection
    // =========================================================================

    @Test
    fun `multi-line data variable tracks parenthesis depth and ignores parens in strings`() {
        val md = """
            @products([
              {"id": "p1", "name": "Widget (Standard)"},
              {"id": "p2", "name": "Gadget (Pro Edition)"}
            ])
        """.trimIndent()

        val parsed = parseDoc(md)
        val products = parsed.variables["products"] as? MarkdownVariable.ArrayVal
        assertNotNull(products)
        assertEquals(2, products!!.items.size)
        val first = products.items[0] as MarkdownVariable.ObjectVal
        assertEquals("Widget (Standard)", first.properties["name"]?.asString())
        val second = products.items[1] as MarkdownVariable.ObjectVal
        assertEquals("Gadget (Pro Edition)", second.properties["name"]?.asString())
    }

    @Test
    fun `single-line inputs with space-separated key colon value are recognized and seeded`() {
        val md = """
            ??? progress value: 65 total: 100
            ??? vol slider min: 0 max: 100 default: 40
            ??? username: text
            label: "Username"
            default: "anand"
            ???
        """.trimIndent()

        val parsed = parseDoc(md)
        assertEquals(3, parsed.blocks.size)

        val progressInput = (parsed.blocks[0] as MarkdownBlockType.InputBlock).input
        assertEquals(MarkdownInput.InputType.Progress, progressInput.type)
        assertEquals(65.0, progressInput.defaultValue?.asNumber() ?: 0.0, 1e-6)
        assertEquals(100.0, progressInput.max ?: 0.0, 1e-6)

        val sliderInput = (parsed.blocks[1] as MarkdownBlockType.InputBlock).input
        assertEquals("vol", sliderInput.id)
        assertEquals(MarkdownInput.InputType.Slider, sliderInput.type)
        assertEquals(0.0, sliderInput.min ?: -1.0, 1e-6)
        assertEquals(100.0, sliderInput.max ?: -1.0, 1e-6)
        assertEquals(40.0, sliderInput.defaultValue?.asNumber() ?: 0.0, 1e-6)

        val textInput = (parsed.blocks[2] as MarkdownBlockType.InputBlock).input
        assertEquals("username", textInput.id)
        assertEquals(MarkdownInput.InputType.Text, textInput.type)
        assertEquals("anand", textInput.defaultValue?.asString())

        val seeded = mutableMapOf<String, MarkdownVariable>()
        seedDocumentVariablesAndInputDefaults(parsed.blocks, parsed.variables, seeded)
        assertEquals(65.0, seeded["progress"]?.asNumber() ?: 0.0, 1e-6)
        assertEquals(40.0, seeded["vol"]?.asNumber() ?: 0.0, 1e-6)
        assertEquals("anand", seeded["username"]?.asString())
    }

    // =========================================================================
    // 5. Validation Engine Parity (~!=, %, not in, Cross-Field Numeric,
    //    Quote-Aware splitTopLevel, Automatic Email/Phone Validation)
    // =========================================================================

    @Test
    fun `regex not match operator parses before neq and is empty-safe`() {
        val expr = MarkdownRuleExprParser.parse("jobTitle~!=^[a-z]+$")
        assertTrue(expr is MarkdownRuleExpr.RegexNotMatch)

        // Empty field returns false (empty-safe)
        assertFalse(expr.evaluate(mapOf("jobTitle" to MarkdownVariable.StringVal(""))))
        assertFalse(expr.evaluate(emptyMap()))

        // Matching lowercase returns false (does not fail)
        assertFalse(expr.evaluate(mapOf("jobTitle" to MarkdownVariable.StringVal("engineer"))))

        // Non-matching uppercase/digits returns true (fails validation)
        assertTrue(expr.evaluate(mapOf("jobTitle" to MarkdownVariable.StringVal("Engineer123"))))
    }

    @Test
    fun `modulo equals and not-equals rules parse and evaluate`() {
        val modNeq = MarkdownRuleExprParser.parse("qty % 5 != 0")
        assertTrue(modNeq is MarkdownRuleExpr.ModuloNotEquals)
        assertTrue(modNeq.evaluate(mapOf("qty" to MarkdownVariable.NumberVal(7.0))))
        assertFalse(modNeq.evaluate(mapOf("qty" to MarkdownVariable.NumberVal(15.0))))

        val modEq = MarkdownRuleExprParser.parse("qty%2=0")
        assertTrue(modEq is MarkdownRuleExpr.ModuloEquals)
        assertTrue(modEq.evaluate(mapOf("qty" to MarkdownVariable.NumberVal(8.0))))
        assertFalse(modEq.evaluate(mapOf("qty" to MarkdownVariable.NumberVal(9.0))))
    }

    @Test
    fun `not in and neq bracket set rules parse into NotInSet`() {
        val notInExpr = MarkdownRuleExprParser.parse("role not in [admin, editor]")
        assertTrue(notInExpr is MarkdownRuleExpr.NotInSet)
        assertTrue(notInExpr.evaluate(mapOf("role" to MarkdownVariable.StringVal("guest"))))
        assertFalse(notInExpr.evaluate(mapOf("role" to MarkdownVariable.StringVal("admin"))))

        val neqSetExpr = MarkdownRuleExprParser.parse("status!=[active, pending]")
        assertTrue(neqSetExpr is MarkdownRuleExpr.NotInSet)
        assertTrue(neqSetExpr.evaluate(mapOf("status" to MarkdownVariable.StringVal("archived"))))
        assertFalse(neqSetExpr.evaluate(mapOf("status" to MarkdownVariable.StringVal("pending"))))
    }

    @Test
    fun `cross-field numeric comparison resolves state variable on RHS`() {
        val expr1 = MarkdownRuleExprParser.parse("dob >= todayNumeric")
        val expr2 = MarkdownRuleExprParser.parse("dob >= @todayNumeric")

        val validState = mapOf(
            "dob" to MarkdownVariable.NumberVal(19950512.0),
            "todayNumeric" to MarkdownVariable.NumberVal(20260402.0)
        )
        val invalidState = mapOf(
            "dob" to MarkdownVariable.NumberVal(20270101.0),
            "todayNumeric" to MarkdownVariable.NumberVal(20260402.0)
        )

        assertFalse(expr1.evaluate(validState))
        assertTrue(expr1.evaluate(invalidState))
        assertFalse(expr2.evaluate(validState))
        assertTrue(expr2.evaluate(invalidState))
    }

    @Test
    fun `splitTopLevel ignores logical operators inside quotes`() {
        val expr = MarkdownRuleExprParser.parse("""note == "a || b" || note == "c && d"""")
        assertTrue(expr is MarkdownRuleExpr.Or)
        assertTrue(expr.evaluate(mapOf("note" to MarkdownVariable.StringVal("a || b"))))
        assertTrue(expr.evaluate(mapOf("note" to MarkdownVariable.StringVal("c && d"))))
        assertFalse(expr.evaluate(mapOf("note" to MarkdownVariable.StringVal("a"))))
    }

    @Test
    fun `automatic email and phone validation triggers for non-empty invalid inputs`() {
        val md = """
            ??? userEmail email "Email"
            ??? userPhone phone "Phone"
        """.trimIndent()
        val parsed = parseDoc(md)
        val inputs = MarkdownFormValidator.collectInputs(parsed.blocks)
        assertEquals(2, inputs.size)
        assertEquals(MarkdownInput.InputType.Email, inputs[0].type)
        assertEquals(MarkdownInput.InputType.Phone, inputs[1].type)

        // Empty optional fields should not fail automatic format check
        val emptyErrors = MarkdownFormValidator.validate(
            variables = emptyList(),
            values = emptyMap(),
            allInputs = inputs
        )
        assertTrue(emptyErrors.isEmpty())

        // Invalid email and phone should fail
        val invalidErrors = MarkdownFormValidator.validate(
            variables = emptyList(),
            values = mapOf(
                "userEmail" to MarkdownVariable.StringVal("not-an-email"),
                "userPhone" to MarkdownVariable.StringVal("123")
            ),
            allInputs = inputs
        )
        assertNotNull(invalidErrors["userEmail"])
        assertNotNull(invalidErrors["userPhone"])

        // Valid email and phone should pass
        val validErrors = MarkdownFormValidator.validate(
            variables = emptyList(),
            values = mapOf(
                "userEmail" to MarkdownVariable.StringVal("ada@example.com"),
                "userPhone" to MarkdownVariable.StringVal("+1 (555) 234-5678")
            ),
            allInputs = inputs
        )
        assertNull(validErrors["userEmail"])
        assertNull(validErrors["userPhone"])
    }

    // =========================================================================
    // 6. Inline Semantic Style Spans & Interpolation Style Suffixes (No Raw Hex)
    // =========================================================================

    @Test
    fun `inline style spans reject raw hex and resolve semantic and host-registered palettes`() {
        val brandColor = Color(0xFF38BDF8)
        val theme = com.amdui.style.MarkdownTheme(
            customInlineColors = mapOf("brand" to brandColor),
            customInlineFonts = mapOf("price" to androidx.compose.ui.text.SpanStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold))
        )

        // Raw #hex is disallowed and left unstyled
        val rawHex = parseInlineMarkdown(
            text = "Status: {.bold, #38bdf8}SHIPPED{}",
            linkColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Black,
            theme = theme
        )
        assertTrue(rawHex.spanStyles.none { it.item.color == brandColor })

        // Semantic and host-registered font/color tokens resolve cleanly
        val annotated = parseInlineMarkdown(
            text = "Status: {.title2, brand}SHIPPED{} and {.price}49{} and {.italic, .caption}note{}",
            linkColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Black,
            theme = theme
        )
        assertEquals("Status: SHIPPED and 49 and note", annotated.text)
        assertTrue(annotated.spanStyles.any { it.item.fontSize == 20.sp && it.item.fontWeight == FontWeight.SemiBold && it.item.color == brandColor })
        assertTrue(annotated.spanStyles.any { it.item.fontSize == 24.sp && it.item.fontWeight == FontWeight.Bold })
        assertTrue(annotated.spanStyles.any { it.item.fontStyle == FontStyle.Italic && it.item.fontSize == 12.sp })
    }

    @Test
    fun `interpolation with trailing style suffix resolves semantic palettes and rejects raw hex`() {
        val brandColor = Color(0xFF38BDF8)
        val theme = com.amdui.style.MarkdownTheme(
            customInlineColors = mapOf("brand" to brandColor)
        )
        val vars = mapOf("orderStatus" to MarkdownVariable.StringVal("shipped"))

        val hexInterpolated = resolveInterpolation("Order: {{ orderStatus || uppercase }{.bold, #38bdf8}", vars, theme = theme)
        assertEquals("Order: SHIPPED", hexInterpolated)

        val interpolated = resolveInterpolation("Order: {{ orderStatus || uppercase }{.bold, brand}", vars, theme = theme)
        assertEquals("Order: {.bold, brand}SHIPPED{}", interpolated)

        val annotated = parseInlineMarkdown(
            text = interpolated,
            linkColor = Color.Blue,
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Black,
            theme = theme
        )
        assertEquals("Order: SHIPPED", annotated.text)
        assertTrue(annotated.spanStyles.any { it.item.fontWeight == FontWeight.Bold && it.item.color == brandColor })
    }

    // =========================================================================
    // 7. Claude Review Parity: Host State Preservation, Submit Values, Composite
    //    Triggers, Deterministic IDs, Active-Branch Validation, ReDoS Guard,
    //    Date/Countdown/RelativeTime Parity, and Unclosed Action EOF Recovery
    // =========================================================================

    @Test
    fun `seedDocumentVariablesAndInputDefaults preserves host state over document defaults`() {
        val md = """
            @theme("light")
            ??? username: text
            default: "guest"
            ???
        """.trimIndent()
        val parsed = parseDoc(md)
        val state = mutableMapOf<String, MarkdownVariable>(
            "theme" to MarkdownVariable.StringVal("dark"),
            "username" to MarkdownVariable.StringVal("host_admin")
        )
        seedDocumentVariablesAndInputDefaults(parsed.blocks, parsed.variables, state)
        assertEquals("dark", state["theme"]?.asString())
        assertEquals("host_admin", state["username"]?.asString())
    }

    @Test
    fun `executeActionTrigger validates on submit and blocks invalid submit`() {
        val md = """
            ??? email: email
            /// email: empty -> "Email is required"
            ???
        """.trimIndent()
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(md)
        val blocks = accumulator.getResult()
        val inputs = MarkdownFormValidator.collectInputs(blocks)

        // Invalid submit (empty)
        val invalidState = mutableMapOf<String, MarkdownVariable>()
        val invalidErrors = androidx.compose.runtime.mutableStateOf<Map<String, String>>(emptyMap())
        val invalidSucceeded = executeActionTrigger(
            trigger = MarkdownAction.Trigger.Submit("form", listOf("email")),
            state = invalidState,
            documentInputs = inputs,
            documentRules = parser.rules,
            inputErrors = invalidErrors,
            blocks = blocks
        )
        assertFalse(invalidSucceeded)
        assertEquals("Email is required", invalidErrors.value["email"])

        // Valid submit
        val validState = mutableMapOf<String, MarkdownVariable>(
            "email" to MarkdownVariable.StringVal("ada@lovelace.org")
        )
        val validErrors = androidx.compose.runtime.mutableStateOf<Map<String, String>>(emptyMap())
        val validSucceeded = executeActionTrigger(
            trigger = MarkdownAction.Trigger.Submit("form", listOf("email")),
            state = validState,
            documentInputs = inputs,
            documentRules = parser.rules,
            inputErrors = validErrors,
            blocks = blocks
        )
        assertTrue(validSucceeded)
        assertTrue(validErrors.value.isEmpty())
        val actionWithValues = MarkdownAction(
            id = "submitBtn",
            label = "Submit",
            submittedValues = validState.toMap()
        )
        assertEquals("ada@lovelace.org", actionWithValues.submittedValues?.get("email")?.asString())
    }

    @Test
    fun `Trigger helpers findAllOpenPanels, findAllOpenUrls, and findAllActions collect all chained triggers`() {
        val trigger = MarkdownAction.Trigger.parse(
            "action:set:step=2;action:open-panel:p1;action:open-panel:p2;https://example.com;action:customEvt"
        )
        assertEquals(listOf("p1", "p2"), MarkdownAction.Trigger.findAllOpenPanels(trigger).map { it.panelId })
        assertEquals(listOf("https://example.com"), MarkdownAction.Trigger.findAllOpenUrls(trigger).map { it.url })
        assertEquals(listOf("customEvt"), MarkdownAction.Trigger.findAllActions(trigger).map { it.payload })
    }

    @Test
    fun `active-branch validation skips required inputs inside inactive conditional and group branches`() {
        val md = """
            @mode("basic")
            ??? basicName: text
            /// basicName: empty -> "Basic name required"
            ???
            ||| @mode == "advanced"
            ??? advancedKey: text
            /// advancedKey: empty -> "Advanced key required"
            ???
            |||
            ::: card (if: @showSecret)
            ??? secretCode: text
            /// secretCode: empty -> "Secret code required"
            ???
            :::
        """.trimIndent()
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(md)
        val blocks = accumulator.getResult()
        val allInputs = MarkdownFormValidator.collectInputs(blocks)
        assertEquals(3, allInputs.size)

        val values = mapOf(
            "mode" to MarkdownVariable.StringVal("basic"),
            "showSecret" to MarkdownVariable.BoolVal(false),
            "basicName" to MarkdownVariable.StringVal("Ada")
        )
        val activeInputs = MarkdownFormValidator.collectActiveInputs(blocks, values)
        assertEquals(1, activeInputs.size)
        assertEquals("basicName", activeInputs[0].id)

        val errors = MarkdownFormValidator.validate(
            variables = emptyList(),
            values = values,
            allInputs = allInputs,
            documentRules = parser.rules,
            blocks = blocks
        )
        assertTrue("Inactive branch inputs should not produce validation errors: $errors", errors.isEmpty())
    }

    @Test
    fun `deterministic IDs are stable across repeated parses of identical markdown`() {
        val md = """
            ![Demo Video](https://example.com/demo.mp4)
        """.trimIndent()
        val first = parseDoc(md).blocks
        val second = parseDoc(md).blocks
        val media1 = first[0] as MarkdownBlockType.MediaBlock
        val media2 = second[0] as MarkdownBlockType.MediaBlock
        assertEquals(media1.media.id, media2.media.id)

        val chart1 = com.amdui.entity.MarkdownChartParser.buildChartData(
            type = com.amdui.entity.MarkdownChartType.Bar,
            headers = listOf("Month", "Revenue"),
            rows = listOf(listOf("Jan", "100"))
        )!!
        val chart2 = com.amdui.entity.MarkdownChartParser.buildChartData(
            type = com.amdui.entity.MarkdownChartType.Bar,
            headers = listOf("Month", "Revenue"),
            rows = listOf(listOf("Jan", "100"))
        )!!
        assertEquals(chart1.id, chart2.id)
        assertEquals(chart1.series[0].id, chart2.series[0].id)
        assertEquals(chart1.series[0].points[0].id, chart2.series[0].points[0].id)
    }

    @Test
    fun `ReDoS guard rejects nested quantifiers safely`() {
        assertFalse(MarkdownRuleExpr.isSafeRegexPattern("(a+)+$"))
        assertTrue(MarkdownRuleExpr.isSafeRegexPattern("^[A-Za-z0-9]+$"))
        val unsafeExpr = MarkdownRuleExpr.RegexMatch("input", "(a+)+$")
        assertFalse(unsafeExpr.evaluate(mapOf("input" to MarkdownVariable.StringVal("aaaaaaaaaaaaaaaaaaaa!"))))
    }

    @Test
    fun `leading at-sigil in rule expressions and unclosed action fence EOF recovery`() {
        val expr = MarkdownRuleExprParser.parse("@score >= 80 && @role in [admin, member]")
        val state = mapOf(
            "score" to MarkdownVariable.NumberVal(90.0),
            "role" to MarkdownVariable.StringVal("admin")
        )
        assertTrue(expr.evaluate(state))

        val unclosedActionMd = """
            !!! saveBtn
            trigger: action:submit
            ---
            Save Changes
        """.trimIndent()
        val parsed = parseDoc(unclosedActionMd)
        assertEquals(1, parsed.blocks.size)
        val actionBlock = parsed.blocks[0] as MarkdownBlockType.ActionBlock
        assertEquals("saveBtn", actionBlock.action.id)
        assertEquals("Save Changes", actionBlock.action.label)

        val diagnostics = MarkdownSAXParser.lint(unclosedActionMd)
        assertEquals(1, diagnostics.size)
        assertEquals("!!!", diagnostics[0].fence)
    }

    @Test
    fun `date, percent, countdown, and relativeTime filters match cross-platform spec`() {
        com.amdui.parser.InlineMarkdownParser.resetCountdownAnchors()
        val vars = mapOf(
            "d" to MarkdownVariable.from("2025-12-31"),
            "ratio" to MarkdownVariable.NumberVal(0.256),
            "wholePct" to MarkdownVariable.NumberVal(42.0),
            "phone" to MarkdownVariable.StringVal("4155550199")
        )
        assertEquals("12/31/25", resolveInterpolation("{{ d || date-short }}", vars))
        assertEquals("December 31, 2025", resolveInterpolation("{{ d || date-long }}", vars))
        assertEquals("25.6%", resolveInterpolation("{{ ratio || percent }}", vars))
        assertEquals("42%", resolveInterpolation("{{ wholePct || percent }}", vars))
        assertEquals("(415) 555-0199", resolveInterpolation("{{ phone || phone }}", vars))

        val nowMs = 1_700_000_000_000L
        assertEquals(
            "just now",
            com.amdui.parser.InlineMarkdownParser.applyFormat(
                "relativeTime",
                "",
                null,
                MarkdownVariable.DateVal(nowMs - 2000L),
                referenceTimestampMs = nowMs
            )
        )
        assertEquals(
            "in 5m",
            com.amdui.parser.InlineMarkdownParser.applyFormat(
                "relativeTime",
                "",
                null,
                MarkdownVariable.DateVal(nowMs + 300_000L),
                referenceTimestampMs = nowMs
            )
        )
    }

    // =========================================================================
    // 8. P0 Parity Audit Fixes: Spacers, Composite Order, Metric Arrows, Dark Theme
    // =========================================================================

    @Test
    fun `action row preserves flexible spacer blocks for split and right-aligned rows`() {
        val splitDoc = parseDoc("[Back](action:back){ghost} ... [Continue](action:next){primary}")
        val rowGroup = splitDoc.blocks.single() as MarkdownBlockType.GroupBlock
        assertEquals(3, rowGroup.children.size)
        assertTrue(rowGroup.children[0] is MarkdownBlockType.ActionBlock)
        assertTrue((rowGroup.children[1] as? MarkdownBlockType.GroupBlock)?.style is MarkdownGroup.Style.Spacer)
        assertTrue(rowGroup.children[2] is MarkdownBlockType.ActionBlock)

        val rightDoc = parseDoc("... [Submit](action:go){primary}")
        val rightGroup = rightDoc.blocks.single() as MarkdownBlockType.GroupBlock
        assertEquals(2, rightGroup.children.size)
        assertTrue((rightGroup.children[0] as? MarkdownBlockType.GroupBlock)?.style is MarkdownGroup.Style.Spacer)
        assertTrue(rightGroup.children[1] is MarkdownBlockType.ActionBlock)
    }

    @Test
    fun `composite submit followed by set aborts before mutating state on validation failure`() {
        val doc = parseDoc("""
            ??? email "Email" required
        """.trimIndent())
        val inputs = com.amdui.parser.MarkdownFormValidator.collectInputs(doc.blocks)
        val state = mutableMapOf<String, MarkdownVariable>(
            "email" to MarkdownVariable.StringVal(""),
            "step" to MarkdownVariable.NumberVal(1.0)
        )
        val trigger = MarkdownAction.Trigger.parse("submit: signup; set: step = 2")
        val proceeded = com.amdui.ui.executeActionTrigger(
            trigger = trigger,
            state = state,
            documentInputs = inputs,
            documentRules = emptyList(),
            inputErrors = null,
            blocks = doc.blocks
        )
        assertFalse(proceeded)
        assertEquals(1.0, state["step"]?.asNumber())
    }

    @Test
    fun `metric KPI delta preserves directional arrows for inverted good and bad sentiment and supports bare neutral`() {
        val (_, goodDecline) = com.amdui.entity.MarkdownMetricDelta.parse("1.18% {-0.4% good}")
        assertNotNull(goodDecline)
        assertEquals("↓", goodDecline!!.arrow)
        assertEquals(com.amdui.entity.MarkdownMetricDelta.Polarity.Positive, goodDecline.polarity)

        val (_, badIncrease) = com.amdui.entity.MarkdownMetricDelta.parse("4.8% {+1.2% bad}")
        assertNotNull(badIncrease)
        assertEquals("↑", badIncrease!!.arrow)
        assertEquals(com.amdui.entity.MarkdownMetricDelta.Polarity.Negative, badIncrease.polarity)

        val (_, neutral) = com.amdui.entity.MarkdownMetricDelta.parse("99.98% {neutral}")
        assertNotNull(neutral)
        assertEquals("→", neutral!!.arrow)
        assertEquals(com.amdui.entity.MarkdownMetricDelta.Polarity.Neutral, neutral.polarity)
    }

    @Test
    fun `darkMarkdownTheme provides high-contrast light onSurface colors`() {
        val darkTheme = com.amdui.style.darkMarkdownTheme()
        assertTrue(darkTheme.colors.onSurface.luminance() > 0.5f)
        assertTrue(darkTheme.colors.surface.luminance() < 0.2f)
    }
}
