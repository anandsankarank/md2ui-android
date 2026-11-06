package com.amdui.parser

import com.amdui.entity.MarkdownAction
import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownGroup
import com.amdui.entity.MarkdownRuleExpr
import com.amdui.entity.MarkdownVariable
import com.amdui.entity.toCellModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownSAXParserTest {

    private fun parseToBlocks(markdown: String): Pair<MarkdownSAXParser, List<MarkdownBlockType>> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return Pair(parser, accumulator.getResult())
    }

    @Test
    fun testParseSimpleDocument() {
        val md = """
            # Header Title
            This is a normal paragraph with **bold** text.
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        assertTrue(blocks.isNotEmpty())
        val header = blocks.filterIsInstance<MarkdownBlockType.Header>().firstOrNull()
        assertNotNull(header)
        assertEquals("Header Title", header?.text)
        assertEquals(1, header?.level)

        val paragraph = blocks.filterIsInstance<MarkdownBlockType.Paragraph>().firstOrNull()
        assertNotNull(paragraph)
        assertEquals("This is a normal paragraph with **bold** text.", paragraph?.text)
    }

    @Test
    fun testParseDataAndLoopExpansion() {
        val md = """
            @albums([
              {"id": "alb1", "title": "Abbey Road", "year": "1969"},
              {"id": "alb2", "title": "Let It Be", "year": "1970"}
            ])

            ::: grid (columns: 2)
            ~~~ albums as album
            ::: card
            ### {{album.title}}
            Year: {{album.year}}
            :::
            ~~~
            :::
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        // Verify dataset was loaded
        assertTrue(parser.parsedRecords.containsKey("albums"))
        assertEquals(2, parser.parsedRecords["albums"]?.size)

        // Find outer grid block
        val grid = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull {
            it.layout == MarkdownGroup.Layout.Grid
        }
        assertNotNull("Grid group should exist", grid)
        assertEquals("2", grid?.attributes?.get("columns"))

        // The grid children should contain 2 card blocks from loop expansion
        val cards = grid?.children?.filterIsInstance<MarkdownBlockType.GroupBlock>() ?: emptyList()
        assertEquals(2, cards.size)

        val card1Children = cards[0].children
        val card1Header = card1Children.filterIsInstance<MarkdownBlockType.Header>().firstOrNull()
        assertEquals("Abbey Road", card1Header?.text)

        val card1Para = card1Children.filterIsInstance<MarkdownBlockType.Paragraph>().firstOrNull()
        assertEquals("Year: 1969", card1Para?.text)

        val card2Children = cards[1].children
        val card2Header = card2Children.filterIsInstance<MarkdownBlockType.Header>().firstOrNull()
        assertEquals("Let It Be", card2Header?.text)

        val card2Para = card2Children.filterIsInstance<MarkdownBlockType.Paragraph>().firstOrNull()
        assertEquals("Year: 1970", card2Para?.text)
    }

    @Test
    fun testParseConditionalsAndElse() {
        val md = """
            ||| selectedAlbum == "none"
            No album selected
            else:
            Album is selected
            |||
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val cond = blocks.filterIsInstance<MarkdownBlockType.ConditionalBlock>().firstOrNull()
        assertNotNull("Conditional block should exist", cond)
        assertEquals("""selectedAlbum == "none"""", cond?.condition)

        val truePara = cond?.trueChildren?.filterIsInstance<MarkdownBlockType.Paragraph>()?.firstOrNull()
        assertEquals("No album selected", truePara?.text)

        val elsePara = cond?.elseChildren?.filterIsInstance<MarkdownBlockType.Paragraph>()?.firstOrNull()
        assertEquals("Album is selected", elsePara?.text)
    }

    @Test
    fun testParseActionAndInput() {
        val md = """
            ??? filterJohn: singleSelection
            bind: filterMember
            group: members
            ---
            **John**
            ???

            !!! selectAll
            trigger: set: filterMember = [filterJohn, filterPaul]
            ---
            Select All
            !!!
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val inputBlock = blocks.filterIsInstance<MarkdownBlockType.InputBlock>().firstOrNull()
        assertNotNull("InputBlock should exist", inputBlock)
        assertEquals("filterMember", inputBlock?.input?.attributes?.get("bind"))
        assertEquals("members", inputBlock?.input?.attributes?.get("group"))
        assertEquals("John", inputBlock?.input?.label)

        val actionBlock = blocks.filterIsInstance<MarkdownBlockType.ActionBlock>().firstOrNull()
        assertNotNull("ActionBlock should exist", actionBlock)
        assertEquals("Select All", actionBlock?.action?.label)
        val trigger = actionBlock?.action?.trigger as? MarkdownAction.Trigger.Set
        assertNotNull("Trigger should be Set", trigger)
        assertEquals("filterMember", trigger?.key)
        assertEquals("[filterJohn, filterPaul]", trigger?.value)
    }

    @Test
    fun testRuleEvaluation() {
        val expr = MarkdownRuleExprParser.parse("selected = [opt1, opt2]")
        assertNotNull(expr)

        val stateMatching = mapOf(
            "selected" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("opt1")))
        )
        assertTrue(expr?.evaluate(stateMatching) == true)

        val stateNonMatching = mapOf(
            "selected" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("opt3")))
        )
        assertTrue(expr?.evaluate(stateNonMatching) == false)
    }

    @Test
    fun testParseAllIOSSampleDocuments() {
        val files = listOf(
            "../sample/src/main/assets/Guide.md",
            "../sample/src/main/assets/mdui/AlbumSample.mdui",
            "../sample/src/main/assets/mdui/AppointmentSurvey.mdui",
            "../sample/src/main/assets/mdui/Charts.mdui",
            "../sample/src/main/assets/mdui/Checkout.mdui",
            "../sample/src/main/assets/mdui/Dashboard.mdui",
            "../sample/src/main/assets/mdui/Examples.mdui",
            "../sample/src/main/assets/mdui/Sample.mdui",
            "../sample/src/main/assets/mdui/Showcase.mdui",
            "../sample/src/main/assets/mdui/Todo.mdui"
        )

        for (filePath in files) {
            val file = java.io.File(filePath)
            assertTrue("File should exist: ${file.absolutePath}", file.exists())
            val content = file.readText()
            val (parser, blocks) = parseToBlocks(content)
            assertNotNull("Parser should succeed for ${file.name}", parser)
            assertTrue("Should produce parsed blocks for ${file.name}", blocks.isNotEmpty())
        }
    }

    @Test
    fun testCommentsAreIgnored() {
        val md = """
            # Survey
            <!-- this is a single line comment -->
            // this is a line comment
            <!--
            multi-line comment
            should also be ignored
            -->
            Actual content paragraph
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val paragraphs = blocks.filterIsInstance<MarkdownBlockType.Paragraph>()
        assertEquals(1, paragraphs.size)
        assertEquals("Actual content paragraph", paragraphs[0].text)
    }

    @Test
    fun testNestedLoopExpansion() {
        val md = """
            @questions([
              {"id": 1, "prompt": "Q1", "options": ["A", "B"]},
              {"id": 2, "prompt": "Q2", "options": ["C"]}
            ])
            @total(questions.count)

            ~~~ questions as question
            ### {{question.prompt}}
            ~~~ question.options as option
            ??? singleSelection "{{option}}" group:choice_{{question.id}}
            ~~~
            ~~~
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        assertEquals(2.0, (parser.variables["total"] as? MarkdownVariable.NumberVal)?.value)
        
        val headers = blocks.filterIsInstance<MarkdownBlockType.Header>()
        assertEquals(2, headers.size)
        assertEquals("Q1", headers[0].text)
        assertEquals("Q2", headers[1].text)

        val inputs = blocks.filterIsInstance<MarkdownBlockType.InputBlock>()
        assertEquals(3, inputs.size)
        assertEquals("A", inputs[0].input.label)
        assertEquals("choice_1", inputs[0].input.attributes["group"])
        assertEquals("B", inputs[1].input.label)
        assertEquals("choice_1", inputs[1].input.attributes["group"])
        assertEquals("C", inputs[2].input.label)
        assertEquals("choice_2", inputs[2].input.attributes["group"])
    }

    @Test
    fun testAppointmentSurveyDetailedParsing() {
        val file = java.io.File("../sample/src/main/assets/mdui/AppointmentSurvey.mdui")
        val content = file.readText()
        val (parser, blocks) = parseToBlocks(content)

        assertEquals(3.0, (parser.variables["totalQuestions"] as? MarkdownVariable.NumberVal)?.value)

        fun findAllCards(bList: List<MarkdownBlockType>): List<MarkdownBlockType.GroupBlock> {
            val res = mutableListOf<MarkdownBlockType.GroupBlock>()
            for (b in bList) {
                if (b is MarkdownBlockType.GroupBlock) {
                    if (b.attributes.containsKey("if")) {
                        res.add(b)
                    }
                    res.addAll(findAllCards(b.children))
                } else if (b is MarkdownBlockType.ConditionalBlock) {
                    res.addAll(findAllCards(b.trueChildren))
                    res.addAll(findAllCards(b.elseChildren))
                }
            }
            return res
        }

        val questionCards = findAllCards(blocks).filter { it.attributes["if"]?.contains("questionIndex") == true }
        println("Found question cards: ${questionCards.size}")
        for ((idx, card) in questionCards.withIndex()) {
            println("Card $idx: if=${card.attributes["if"]}, children count=${card.children.size}")
            fun printBlocks(bl: List<MarkdownBlockType>, indent: String = "  ") {
                for (b in bl) {
                    when (b) {
                        is MarkdownBlockType.Header -> println("$indent Header: ${b.text}")
                        is MarkdownBlockType.ActionBlock -> println("$indent Action: ${b.action.id} label=${b.action.label}")
                        is MarkdownBlockType.InputBlock -> println("$indent Input: ${b.input.id} label=${b.input.label}")
                        is MarkdownBlockType.ConditionalBlock -> {
                            println("$indent Cond: ${b.condition}")
                            printBlocks(b.trueChildren, "$indent  (true)")
                            printBlocks(b.elseChildren, "$indent  (else)")
                        }
                        is MarkdownBlockType.GroupBlock -> {
                            println("$indent Group: ${b.style} layout=${b.layout}")
                            printBlocks(b.children, "$indent  ")
                        }
                        else -> println("$indent Block: ${b::class.simpleName}")
                    }
                }
            }
        }
    }

    @Test
    fun testGroupWithBgImageAttribute() {
        val md = """
            ::: card
            bg-image: https://images.unsplash.com/photo-1519681393784-d120267933ba
            ### Welcome Card
            This is content inside card with background image.
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val card = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(card)
        assertEquals("https://images.unsplash.com/photo-1519681393784-d120267933ba", card?.bgImage)
        assertEquals("https://images.unsplash.com/photo-1519681393784-d120267933ba", card?.attributes?.get("bg-image"))
        assertEquals(MarkdownGroup.Style.Card, card?.style)

        // Make sure bg-image was NOT parsed as a paragraph!
        val paragraphs = card?.children?.filterIsInstance<MarkdownBlockType.Paragraph>() ?: emptyList()
        assertEquals(1, paragraphs.size)
        assertEquals("This is content inside card with background image.", paragraphs[0].text)

        val header = card?.children?.filterIsInstance<MarkdownBlockType.Header>()?.firstOrNull()
        assertNotNull(header)
        assertEquals("Welcome Card", header?.text)
    }

    @Test
    fun testAlbumSampleBgImageParsing() {
        val file = java.io.File("../sample/src/main/assets/mdui/AlbumSample.mdui")
        val content = file.readText()
        val (_, blocks) = parseToBlocks(content)

        fun findAllCards(bList: List<MarkdownBlockType>): List<MarkdownBlockType.GroupBlock> {
            val res = mutableListOf<MarkdownBlockType.GroupBlock>()
            for (b in bList) {
                if (b is MarkdownBlockType.GroupBlock) {
                    if (b.bgImage != null) {
                        res.add(b)
                    }
                    res.addAll(findAllCards(b.children))
                } else if (b is MarkdownBlockType.ConditionalBlock) {
                    res.addAll(findAllCards(b.trueChildren))
                    res.addAll(findAllCards(b.elseChildren))
                }
            }
            return res
        }

        val cardsWithBgImage = findAllCards(blocks)
        assertTrue("Album cards with bg-image should be parsed", cardsWithBgImage.isNotEmpty())
        for (card in cardsWithBgImage) {
            val bg = card.bgImage
            assertNotNull(bg)
            assertTrue("bg-image should be expanded URL: $bg", bg!!.startsWith("https://picsum.photos/seed/"))
            val paraTexts = card.children.filterIsInstance<MarkdownBlockType.Paragraph>().map { it.text }
            for (p in paraTexts) {
                assertTrue("Paragraph text should not contain 'bg-image:'", !p.contains("bg-image:"))
            }
        }
    }

    @Test
    fun testHeroWithBgImageAndSeparator() {
        val md = """
            ::: heroBanner
            style: hero
            bg-image: "https://example.com/hero.jpg"
            ---
            # Hero Title
            Subtitle text
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val hero = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(hero)
        assertEquals("https://example.com/hero.jpg", hero?.bgImage)
        assertEquals(MarkdownGroup.Style.Hero, hero?.style)
        assertEquals(2, hero?.children?.size)
    }

    @Test
    fun testBasicTwoZoneAccordionParsing() {
        val md = """
            ^^^ faq-return
            **What is your return policy?**
            vvv
            Items can be returned within 30 days of receipt.
            ^^^
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val accordions = blocks.filterIsInstance<MarkdownBlockType.AccordionBlock>()
        assertEquals(1, accordions.size)
        val acc = accordions[0].accordion
        assertEquals("faq-return", acc.id)
        assertEquals(false, acc.initiallyOpen)
        assertEquals(com.amdui.entity.MarkdownAccordion.Style.Chevron, acc.style)

        assertEquals(1, acc.defaultView.size)
        val defaultPara = acc.defaultView[0] as MarkdownBlockType.Paragraph
        assertEquals("**What is your return policy?**", defaultPara.text)

        assertEquals(1, acc.expandedView.size)
        val expandedPara = acc.expandedView[0] as MarkdownBlockType.Paragraph
        assertEquals("Items can be returned within 30 days of receipt.", expandedPara.text)
    }

    @Test
    fun testAccordionInitiallyOpen() {
        val md = """
            ^^^ faq-shipping open
            How much is shipping?
            vvv
            Standard shipping is free.
            ^^^
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val accordions = blocks.filterIsInstance<MarkdownBlockType.AccordionBlock>()
        assertEquals(1, accordions.size)
        val acc = accordions[0].accordion
        assertEquals("faq-shipping", acc.id)
        assertEquals(true, acc.initiallyOpen)
    }

    @Test
    fun testAccordionStyleProperty() {
        val md = """
            ^^^ specs
            style: showmore
            ---
            **Device Specifications**
            vvv
            Weight: 180g, Battery: 4000mAh
            ^^^
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val accordions = blocks.filterIsInstance<MarkdownBlockType.AccordionBlock>()
        assertEquals(1, accordions.size)
        val acc = accordions[0].accordion
        assertEquals("specs", acc.id)
        assertEquals(com.amdui.entity.MarkdownAccordion.Style.ShowMore, acc.style)
        assertEquals(1, acc.defaultView.size)
        assertEquals(1, acc.expandedView.size)
    }

    @Test
    fun testSampleMduiFaqAccordions() {
        val md = """
            ^^^ faq-install
            **How easy is it to install OrbitMesh?**
            vvv
            OrbitMesh requires no complex wiring or technician visit.
            ^^^

            ^^^ faq-weather
            **Does the hardware work in bad weather?**
            vvv
            Yes. The terminal features an integrated heater.
            ^^^

            ^^^ faq-contract
            **Are there long-term contracts?**
            vvv
            No long-term contracts or cancellation fees.
            ^^^
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val accordions = blocks.filterIsInstance<MarkdownBlockType.AccordionBlock>()
        assertEquals(3, accordions.size)

        assertEquals("faq-install", accordions[0].accordion.id)
        val q1 = accordions[0].accordion.defaultView.filterIsInstance<MarkdownBlockType.Paragraph>().first().text
        assertEquals("**How easy is it to install OrbitMesh?**", q1)
        val a1 = accordions[0].accordion.expandedView.filterIsInstance<MarkdownBlockType.Paragraph>().first().text
        assertEquals("OrbitMesh requires no complex wiring or technician visit.", a1)

        assertEquals("faq-weather", accordions[1].accordion.id)
        val q2 = accordions[1].accordion.defaultView.filterIsInstance<MarkdownBlockType.Paragraph>().first().text
        assertEquals("**Does the hardware work in bad weather?**", q2)

        assertEquals("faq-contract", accordions[2].accordion.id)
        val q3 = accordions[2].accordion.defaultView.filterIsInstance<MarkdownBlockType.Paragraph>().first().text
        assertEquals("**Are there long-term contracts?**", q3)
    }

    @Test
    fun testAccordionSequenceImplicitClose() {
        val md = """
            ^^^ item-1
            Question 1
            vvv
            Answer 1
            ^^^ item-2
            Question 2
            vvv
            Answer 2
            ^^^
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val accordions = blocks.filterIsInstance<MarkdownBlockType.AccordionBlock>()
        assertEquals(2, accordions.size)
        assertEquals("item-1", accordions[0].accordion.id)
        assertEquals("item-2", accordions[1].accordion.id)
    }

    @Test
    fun testCheckoutParsing() {
        val file = java.io.File("/Users/anand/Documents/GitHub/MD2UI/packages/android/sample/src/main/assets/mdui/Checkout.mdui")
        val md = file.readText()

        val (parser, blocks) = parseToBlocks(md)
        val variables = parser.variables

        assertEquals("cart", variables["checkoutStep"]?.asString())
        assertEquals(1.0, variables["headphoneQty"]?.asNumber())
        assertEquals(199.0, variables["headphonePrice"]?.asNumber())

        val cartCard = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>()
            .firstOrNull { it.attributes["if"]?.contains("checkoutStep") == true }
        assertNotNull(cartCard)

        val ifExpr = cartCard!!.attributes["if"]!!
        val expr = MarkdownRuleExprParser.parse(ifExpr)
        assertTrue(expr.evaluate(variables))

        // Check headphone item column is present and active
        val headphoneCol = cartCard.children.filterIsInstance<MarkdownBlockType.GroupBlock>()
            .firstOrNull { it.attributes["if"]?.contains("headphoneQty") == true }
        assertNotNull(headphoneCol)
        assertTrue(MarkdownRuleExprParser.parse(headphoneCol!!.attributes["if"]!!).evaluate(variables))

        // Check image has parsed width and height 72
        val row = headphoneCol.children.filterIsInstance<MarkdownBlockType.GroupBlock>().first()
        val img = row.children.filterIsInstance<MarkdownBlockType.ImageBlock>().first()
        assertEquals(72.0, img.width)
        assertEquals(72.0, img.height)

        // Compound rule evaluation test
        val emptyCartExpr = MarkdownRuleExprParser.parse("headphoneQty == 0 and cableQty == 0 and walletQty == 0")
        assertFalse(emptyCartExpr.evaluate(variables))

        val shippingCard = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>()
            .firstOrNull { it.children.any { c -> c is MarkdownBlockType.Header && c.text.contains("Shipping Address") } }
        assertNotNull(shippingCard)
        assertEquals(MarkdownGroup.Layout.Column, shippingCard!!.layout)
        assertEquals(4, shippingCard.children.size)

        val shippingRow = shippingCard.children[3] as MarkdownBlockType.GroupBlock
        assertEquals(MarkdownGroup.Layout.Row, shippingRow.layout)
        assertEquals(2, shippingRow.children.size)
        assertTrue(shippingRow.children[0] is MarkdownBlockType.InputBlock)
        assertEquals("city", (shippingRow.children[0] as MarkdownBlockType.InputBlock).input.id)
        assertTrue(shippingRow.children[1] is MarkdownBlockType.InputBlock)
        assertEquals("postalCode", (shippingRow.children[1] as MarkdownBlockType.InputBlock).input.id)
    }

    @Test
    fun testAppointmentSurveyParsing() {
        val file = java.io.File("/Users/anand/Documents/GitHub/MD2UI/packages/android/sample/src/main/assets/mdui/AppointmentSurvey.mdui")
        val md = file.readText()

        val (parser, blocks) = parseToBlocks(md)
        val variables = parser.variables

        // surveySubmitted should be BoolVal(false)
        val surveySubmitted = variables["surveySubmitted"]
        assertNotNull(surveySubmitted)
        assertTrue(surveySubmitted is com.amdui.entity.MarkdownVariable.BoolVal)
        assertFalse((surveySubmitted as com.amdui.entity.MarkdownVariable.BoolVal).value)

        // Truthy should evaluate to false
        val surveySubmittedExpr = MarkdownRuleExprParser.parse("surveySubmitted")
        assertFalse(surveySubmittedExpr.evaluate(variables))

        // Question 1 condition check
        val q1Expr = MarkdownRuleExprParser.parse("questionIndex == 1")
        assertTrue(q1Expr.evaluate(variables))
    }

    @Test
    fun testSwitchBlockParsing() {
        val md = """
            ||| switch agentState
            case idle:
            #### Need Live Assistance?
            Our customer support team is available 24/7.
            !!! connectAgentBtn
            trigger: set:agentState=connecting
            style: primary
            ---
            Connect with Live Agent →
            !!!

            case connecting:
            after: 2s -> waiting
            #### Connecting to Support Network…

            case waiting:
            after: 3s -> connected
            #### Agent Dispatch Connected ✓

            case connected:
            #### Live Session with Support

            default:
            Session ended.
            |||
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val switchBlock = blocks.filterIsInstance<MarkdownBlockType.SwitchBlock>().firstOrNull()
        assertNotNull(switchBlock)
        assertEquals("agentState", switchBlock?.variable)
        assertEquals(4, switchBlock?.branches?.size)

        val idleBranch = switchBlock?.branches?.get(0)
        assertEquals("idle", idleBranch?.caseValue)
        assertTrue(idleBranch?.children?.any { it is MarkdownBlockType.Header } == true)
        assertTrue(idleBranch?.children?.any { it is MarkdownBlockType.ActionBlock } == true)

        val connectingBranch = switchBlock?.branches?.get(1)
        assertEquals("connecting", connectingBranch?.caseValue)
        assertEquals(2.0, connectingBranch?.transitionDelay)
        assertEquals("waiting", connectingBranch?.transitionTarget)

        val waitingBranch = switchBlock?.branches?.get(2)
        assertEquals("waiting", waitingBranch?.caseValue)
        assertEquals(3.0, waitingBranch?.transitionDelay)
        assertEquals("connected", waitingBranch?.transitionTarget)

        val connectedBranch = switchBlock?.branches?.get(3)
        assertEquals("connected", connectedBranch?.caseValue)

        assertEquals(1, switchBlock?.defaultChildren?.size)
        val defaultP = switchBlock?.defaultChildren?.first() as? MarkdownBlockType.Paragraph
        assertEquals("Session ended.", defaultP?.text)
    }

    @Test
    fun testRichMediaParsing() {
        val md = """
            ![video: "SwiftUI Spatial Audio & Video Showcase"](https://cdn.plyr.io/static/demo/View_From_A_Blue_Moon_Trailer-576p.mp4){poster:"https://cdn.plyr.io/static/demo/View_From_A_Blue_Moon_Trailer-HD.jpg" ratio:16/9 controls}

            ![audio: "Synthwave Horizon (Ambient Mix)"](https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3){artist:"MarkdownUI Audio Lab" poster:"https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=400&q=80"}

            ![embed: "WWDC Developer Keynote Highlights"](https://www.youtube.com/watch?v=dQw4w9WgXcQ){ratio:16/9}

            ::: video https://example.com/demo.mp4
            title: Test Video
            poster: https://example.com/poster.jpg
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val mediaBlocks = blocks.filterIsInstance<MarkdownBlockType.MediaBlock>()
        assertEquals(4, mediaBlocks.size)

        val video = mediaBlocks[0].media
        assertEquals(com.amdui.entity.MarkdownMediaKind.Video, video.kind)
        assertEquals("SwiftUI Spatial Audio & Video Showcase", video.title)
        assertEquals("https://cdn.plyr.io/static/demo/View_From_A_Blue_Moon_Trailer-HD.jpg", video.posterUrl)
        assertEquals(16.0 / 9.0, video.aspectRatio!!, 0.001)
        assertTrue(video.controls)

        val audio = mediaBlocks[1].media
        assertEquals(com.amdui.entity.MarkdownMediaKind.Audio, audio.kind)
        assertEquals("Synthwave Horizon (Ambient Mix)", audio.title)
        assertEquals("MarkdownUI Audio Lab", audio.artist)

        val embed = mediaBlocks[2].media
        assertEquals(com.amdui.entity.MarkdownMediaKind.Embed, embed.kind)
        assertEquals("WWDC Developer Keynote Highlights", embed.title)
        assertEquals("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?playsinline=1&enablejsapi=1", embed.resolvedEmbedUrl)

        val videoFence = mediaBlocks[3].media
        assertEquals(com.amdui.entity.MarkdownMediaKind.Video, videoFence.kind)
        assertEquals("Test Video", videoFence.title)
        assertEquals("https://example.com/demo.mp4", videoFence.url)
        assertEquals("https://example.com/poster.jpg", videoFence.posterUrl)
    }

    @Test
    fun testShowcaseParsing() {
        val file = java.io.File("/Users/anand/Documents/GitHub/MD2UI/packages/android/sample/src/main/assets/mdui/Showcase.mdui")
        val md = file.readText()

        val (_, blocks) = parseToBlocks(md)
        assertTrue(blocks.isNotEmpty())

        // Check Flow layout container is parsed
        val neutralCards = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>()
        val flowContainer = neutralCards.flatMap { it.children }
            .filterIsInstance<MarkdownBlockType.GroupBlock>()
            .firstOrNull { it.layout == MarkdownGroup.Layout.Flow }
        assertNotNull(flowContainer)
        assertTrue(flowContainer!!.children.size >= 8)

        // Check Multi-state Switch blocks are parsed
        val switchBlocks = blocks.flatMap { block ->
            if (block is MarkdownBlockType.GroupBlock) {
                block.children.filterIsInstance<MarkdownBlockType.SwitchBlock>()
            } else if (block is MarkdownBlockType.SwitchBlock) {
                listOf(block)
            } else emptyList()
        }
        assertTrue(switchBlocks.any { it.variable == "agentState" })
        val agentSwitch = switchBlocks.first { it.variable == "agentState" }
        assertEquals(4, agentSwitch.branches.size)

        // Check Rich Media blocks are parsed
        val mediaBlocks = blocks.flatMap { block ->
            if (block is MarkdownBlockType.GroupBlock) {
                block.children.filterIsInstance<MarkdownBlockType.MediaBlock>()
            } else if (block is MarkdownBlockType.MediaBlock) {
                listOf(block)
            } else emptyList()
        }
        assertEquals(3, mediaBlocks.size)
        assertTrue(mediaBlocks.any { it.media.kind == com.amdui.entity.MarkdownMediaKind.Video })
        assertTrue(mediaBlocks.any { it.media.kind == com.amdui.entity.MarkdownMediaKind.Audio })
        assertTrue(mediaBlocks.any { it.media.kind == com.amdui.entity.MarkdownMediaKind.Embed })
    }

    @Test
    fun testCheckoutFormulasAndFormatting() {
        val md = """
            @headphonePrice(199.00)
            @headphoneQty(1)
            @cablePrice(29.00)
            @cableQty(1)
            @walletPrice(60.00)
            @walletQty(1)
            @shippingOption(shipGround)
            @subtotal(headphonePrice * headphoneQty + cablePrice * cableQty + walletPrice * walletQty)
            @shippingFee(case(shippingOption, shipExpress: 15.00, shipSameDay: 25.00, 0.00))
            @tax(subtotal * 8.25%)
            @total(subtotal + tax + shippingFee)

            - Subtotal: **{{ subtotal | currency }}**
            - Delivery: **{{ shippingFee | currency }}**
            - Estimated Tax: **{{ tax | currency }}**
            - Total: **{{ total | currency }}**

            [Pay {{ total | currency }} Now](action:submit:order){primary}
            [🔄 **Return & Exchange Policy** — 30-day hassle-free return guarantee](action:open-panel:returnPolicy){chevron}
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)
        val vars = parser.variables

        val subtotal = MarkdownArithmeticEvaluator.evaluate("subtotal", vars)
        assertEquals(288.0, subtotal ?: 0.0, 0.01)

        val shipping = MarkdownArithmeticEvaluator.evaluate("shippingFee", vars)
        assertEquals(0.0, shipping ?: -1.0, 0.01)

        val tax = MarkdownArithmeticEvaluator.evaluate("tax", vars)
        assertEquals(23.76, tax ?: 0.0, 0.01)

        val total = MarkdownArithmeticEvaluator.evaluate("total", vars)
        assertEquals(311.76, total ?: 0.0, 0.01)

        val interpolatedBtn = com.amdui.ui.resolveInterpolation("Pay {{ total | currency }} Now", vars)
        assertEquals("Pay $311.76 Now", interpolatedBtn)

        val sanitizedPay = com.amdui.ui.sanitizePlatformSymbols("Pay Apple Pay (Instant & Secure)")
        assertEquals("Apple Pay (Instant & Secure)", sanitizedPay)

        val actionBlock = blocks.filterIsInstance<MarkdownBlockType.ActionBlock>().firstOrNull { it.action.attributes.containsKey("chevron") }
        assertNotNull(actionBlock)
        val cell = actionBlock!!.action.toCellModel(actionBlock.action.label)
        assertEquals("🔄", cell.icon)
        assertEquals("Return & Exchange Policy", cell.title)
        assertEquals("30-day hassle-free return guarantee", cell.subtitle)
    }

    @Test
    fun testCheckoutPanelParsing() {
        val md = """
            ::: tableview
            [🛡️ **Purchase Protection** — 100% money-back guarantee within 30 days](action:open-panel:returnPolicy){chevron}
            ***
            [🚚 **Complimentary Delivery** — Free ground shipping on orders over $50](action:open-panel:deliveryPolicy; set:shippingOption=shipGround){chevron}
            :::

            >>> returnPolicy
            title: Return & Exchange Policy
            displayMode: sheet
            ---
            ### 30-Day Money-Back Guarantee
            We accept returns for all retail orders within **30 days** of delivery.
            >>>

            >>> deliveryPolicy
            title: Complimentary Delivery
            displayMode: sheet
            ---
            ### 🚚 Free Standard Ground Delivery
            All retail orders over **${'$'}50.00** automatically qualify for complimentary Standard Ground delivery.
            >>>
        """.trimIndent()

        val (parser, blocks) = parseToBlocks(md)

        // Verify panels registered
        assertTrue(parser.panelDefinitions.containsKey("returnPolicy"))
        val returnPanel = parser.panelDefinitions["returnPolicy"]!!
        assertEquals("Return & Exchange Policy", returnPanel.title)
        assertEquals("sheet", returnPanel.displayMode)
        assertTrue(returnPanel.rawMarkdown.contains("### 30-Day Money-Back Guarantee"))

        assertTrue(parser.panelDefinitions.containsKey("deliveryPolicy"))
        val deliveryPanel = parser.panelDefinitions["deliveryPolicy"]!!
        assertEquals("Complimentary Delivery", deliveryPanel.title)
        assertEquals("sheet", deliveryPanel.displayMode)
        assertTrue(deliveryPanel.rawMarkdown.contains("### 🚚 Free Standard Ground Delivery"))

        // Verify action triggers
        val group = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(group)
        val actions = group!!.children.filterIsInstance<MarkdownBlockType.ActionBlock>().map { it.action }
        assertEquals(2, actions.size)

        // Action 1: Purchase Protection
        val act1 = actions[0]
        val openPanel1 = MarkdownAction.Trigger.findOpenPanel(act1.trigger)
        assertNotNull(openPanel1)
        assertEquals("returnPolicy", openPanel1?.panelId)

        // Action 2: Complimentary Delivery (Composite trigger with open-panel and set)
        val act2 = actions[1]
        val openPanel2 = MarkdownAction.Trigger.findOpenPanel(act2.trigger)
        assertNotNull(openPanel2)
        assertEquals("deliveryPolicy", openPanel2?.panelId)
        assertTrue(act2.trigger is MarkdownAction.Trigger.Composite)
        val composite = act2.trigger as MarkdownAction.Trigger.Composite
        val setTrigger = composite.triggers.filterIsInstance<MarkdownAction.Trigger.Set>().firstOrNull()
        assertNotNull(setTrigger)
        assertEquals("shippingOption", setTrigger?.key)
        assertEquals("shipGround", setTrigger?.value)
    }

    @Test
    fun testRowWithGroupAttributeAndActions() {
        val md = """
            ::: row
            Qty: **2**
            [−](action:set:headphoneQty=headphoneQty - 1){ghost disabled:"headphoneQty <= 1"}
            [+](action:set:headphoneQty=headphoneQty + 1){ghost}
            [Remove](action:set:headphoneQty=0){ghost}
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val row = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(row)
        // Qty: **2** should be treated as group attribute, NOT a child element
        assertEquals("**2**", row!!.attributes["Qty"])
        assertEquals("**2**", row.attributes["qty"])
        assertEquals(3, row.children.size)

        // Child 0 must be action [-] with ghost style and disabled attribute
        assertTrue(row.children[0] is MarkdownBlockType.ActionBlock)
        val act1 = (row.children[0] as MarkdownBlockType.ActionBlock).action
        assertEquals("−", act1.label)
        assertEquals(MarkdownAction.Style.Ghost, act1.style)
        assertEquals("headphoneQty <= 1", act1.attributes["disabled"])

        // Child 1 must be action [+] with ghost style
        assertTrue(row.children[1] is MarkdownBlockType.ActionBlock)
        val act2 = (row.children[1] as MarkdownBlockType.ActionBlock).action
        assertEquals("+", act2.label)
        assertEquals(MarkdownAction.Style.Ghost, act2.style)

        // Child 2 must be action [Remove] with ghost style
        assertTrue(row.children[2] is MarkdownBlockType.ActionBlock)
        val act3 = (row.children[2] as MarkdownBlockType.ActionBlock).action
        assertEquals("Remove", act3.label)
        assertEquals(MarkdownAction.Style.Ghost, act3.style)
    }

    @Test
    fun testRowWithEmptyLineBeforeParagraph() {
        val md = """
            ::: row

            Qty: **2**
            [−](action:set:headphoneQty=headphoneQty - 1){ghost disabled:"headphoneQty <= 1"}
            :::
        """.trimIndent()

        val (_, blocks) = parseToBlocks(md)
        val row = blocks.filterIsInstance<MarkdownBlockType.GroupBlock>().firstOrNull()
        assertNotNull(row)
        // Empty line ends the header, so Qty is parsed as paragraph content
        assertEquals(2, row!!.children.size)
        assertTrue(row.children[0] is MarkdownBlockType.Paragraph)
        assertEquals("Qty: **2**", (row.children[0] as MarkdownBlockType.Paragraph).text)
        assertTrue(row.children[1] is MarkdownBlockType.ActionBlock)
    }
}




