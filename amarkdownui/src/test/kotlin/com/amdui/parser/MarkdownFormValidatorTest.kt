package com.amdui.parser

import com.amdui.entity.MarkdownBlockType
import com.amdui.entity.MarkdownInput
import com.amdui.entity.MarkdownInputValidationRule
import com.amdui.entity.MarkdownRule
import com.amdui.entity.MarkdownRuleExpr
import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownFormValidatorTest {

    private fun parseInputs(markdown: String): List<MarkdownInput> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)
        return MarkdownFormValidator.collectInputs(accumulator.getResult())
    }

    private fun validate(
        markdown: String,
        values: Map<String, MarkdownVariable>,
        submitVariables: List<String> = emptyList()
    ): Map<String, String> {
        val parser = MarkdownSAXParser()
        val accumulator = MarkdownUIAccumulator()
        parser.listener = accumulator
        parser.parse(markdown)

        val blocks = accumulator.getResult()
        val allInputs = MarkdownFormValidator.collectInputs(blocks)
        val docRules = parser.rules

        return MarkdownFormValidator.validate(
            variables = submitVariables,
            values = values,
            allInputs = allInputs,
            documentRules = docRules
        )
    }

    // MARK: - Input Collection Across Container Types

    @Test
    fun testCollectInputsFromAllContainerTypes() {
        val md = """
            ??? username
            required: Username required
            ???

            ::: card
            ??? email
            required: Email required
            ???
            :::

            ||| step == 1
            ??? phone
            required: Phone required
            ???
            else:
            ??? altPhone
            required: Alternate phone required
            ???
            |||

            ||| switch step
            case 1:
            ??? stepOneAnswer
            required: Step 1 answer required
            ???
            case 2:
            ??? stepTwoAnswer
            required: Step 2 answer required
            ???
            |||

            +++ FAQ Accordion
            ??? feedback
            required: Feedback required
            ???
            +++

            - Item with input
              ??? listNote
              required: Note required
              ???

            ... item in items
            ??? itemComment
            required: Comment required
            ???
            ...
        """.trimIndent()

        val inputs = parseInputs(md)
        val ids = inputs.map { it.id }

        assertTrue(ids.contains("username"))
        assertTrue(ids.contains("email"))
        assertTrue(ids.contains("phone"))
        assertTrue(ids.contains("altPhone"))
        assertTrue(ids.contains("stepOneAnswer"))
        assertTrue(ids.contains("stepTwoAnswer"))
        assertTrue(ids.contains("feedback"))
        assertTrue(ids.contains("listNote"))
        assertTrue(ids.contains("itemComment"))
        assertEquals(9, inputs.size)
    }

    // MARK: - Multiple Rules Cascading (First Failing Wins)

    @Test
    fun testMultipleValidationCascading() {
        val markdown = """
            ??? jobTitle
            typeOf: text
            label: Job Title
            required: Job title is required.
            rule: length < 3 -> "Must be at least 3 characters."
            rule: length > 30 -> "Must not exceed 30 characters."
            rule: !matches("^[a-zA-Z ]+$") -> "Letters and spaces only."
            ???
        """.trimIndent()

        val inputs = parseInputs(markdown)
        assertEquals(1, inputs.size)
        assertEquals(4, inputs[0].validationRules.size)

        // Case 1: Empty string -> triggers rule 1 ("Job title is required.")
        val errorsEmpty = validate(markdown, mapOf("jobTitle" to MarkdownVariable.StringVal("")))
        assertEquals("Job title is required.", errorsEmpty["jobTitle"])

        // Case 2: 2 letters -> triggers rule 2 ("Must be at least 3 characters.")
        val errorsTooShort = validate(markdown, mapOf("jobTitle" to MarkdownVariable.StringVal("VP")))
        assertEquals("Must be at least 3 characters.", errorsTooShort["jobTitle"])

        // Case 3: Digits/symbols -> triggers rule 4 ("Letters and spaces only.")
        val errorsDigits = validate(markdown, mapOf("jobTitle" to MarkdownVariable.StringVal("DevOps 123")))
        assertEquals("Letters and spaces only.", errorsDigits["jobTitle"])

        // Case 4: Over 30 characters -> triggers rule 3 ("Must not exceed 30 characters.")
        val longTitle = "Engineering Manager ".repeat(3)
        val errorsTooLong = validate(markdown, mapOf("jobTitle" to MarkdownVariable.StringVal(longTitle)))
        assertEquals("Must not exceed 30 characters.", errorsTooLong["jobTitle"])

        // Case 5: Valid title -> no error
        val errorsValid = validate(markdown, mapOf("jobTitle" to MarkdownVariable.StringVal("Senior Software Engineer")))
        assertTrue(errorsValid.isEmpty())
    }

    // MARK: - Length Comparisons

    @Test
    fun testLengthStringComparisons() {
        val markdown = """
            ??? password
            rule: length < 8 -> "Password must be at least 8 characters."
            ???
        """.trimIndent()

        val shortErr = validate(markdown, mapOf("password" to MarkdownVariable.StringVal("1234567")))
        assertEquals("Password must be at least 8 characters.", shortErr["password"])

        val validErr = validate(markdown, mapOf("password" to MarkdownVariable.StringVal("12345678")))
        assertTrue(validErr.isEmpty())
    }

    @Test
    fun testLengthArrayComparisons() {
        val markdown = """
            ??? skills
            rule: length < 2 -> "Select at least 2 skills."
            rule: length > 4 -> "Select at most 4 skills."
            ???
        """.trimIndent()

        val oneSkill = validate(markdown, mapOf(
            "skills" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("Swift")))
        ))
        assertEquals("Select at least 2 skills.", oneSkill["skills"])

        val fiveSkills = validate(markdown, mapOf(
            "skills" to MarkdownVariable.ArrayVal(listOf("Swift", "Kotlin", "Go", "Rust", "TypeScript").map { MarkdownVariable.StringVal(it) })
        ))
        assertEquals("Select at most 4 skills.", fiveSkills["skills"])

        val threeSkills = validate(markdown, mapOf(
            "skills" to MarkdownVariable.ArrayVal(listOf("Swift", "Kotlin", "Go").map { MarkdownVariable.StringVal(it) })
        ))
        assertTrue(threeSkills.isEmpty())
    }

    // MARK: - Multi-Container Group Selections Validation

    @Test
    fun testMultiContainerGroupSelectionsValidation() {
        val markdown = """
            ::: row
            ::: card
            ??? swift
            typeOf: selections
            group: skills
            rule: empty(skills) -> "Please select at least one skill."
            rule: length(skills) < 2 -> "Please select at least 2 skills."
            rule: length(skills) > 3 -> "You can select at most 3 skills."
            ---
            Swift
            ???
            ??? kotlin
            typeOf: selections
            group: skills
            ---
            Kotlin
            ???
            :::
            ::: card
            ??? go
            typeOf: selections
            group: skills
            ---
            Go
            ???
            ??? rust
            typeOf: selections
            group: skills
            ---
            Rust
            ???
            :::
            :::
        """.trimIndent()

        // Case 1: 0 selected (empty)
        val emptyErr = validate(
            markdown,
            mapOf("skills" to MarkdownVariable.ArrayVal(emptyList())),
            submitVariables = listOf("skills")
        )
        assertEquals("Please select at least one skill.", emptyErr["skills"])

        // Case 2: 1 selected -> triggers min 2
        val oneErr = validate(
            markdown,
            mapOf("skills" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("swift")))),
            submitVariables = listOf("skills")
        )
        assertEquals("Please select at least 2 skills.", oneErr["skills"])

        // Case 3: 4 selected -> triggers max 3
        val fourErr = validate(
            markdown,
            mapOf("skills" to MarkdownVariable.ArrayVal(listOf("swift", "kotlin", "go", "rust").map { MarkdownVariable.StringVal(it) })),
            submitVariables = listOf("skills")
        )
        assertEquals("You can select at most 3 skills.", fourErr["skills"])

        // Case 4: 2 selected -> valid
        val twoErr = validate(
            markdown,
            mapOf("skills" to MarkdownVariable.ArrayVal(listOf("swift", "go").map { MarkdownVariable.StringVal(it) })),
            submitVariables = listOf("skills")
        )
        assertTrue(twoErr.isEmpty())

        // Case 5: 3 selected -> valid
        val threeErr = validate(
            markdown,
            mapOf("skills" to MarkdownVariable.ArrayVal(listOf("swift", "kotlin", "rust").map { MarkdownVariable.StringVal(it) })),
            submitVariables = listOf("skills")
        )
        assertTrue(threeErr.isEmpty())
    }

    // MARK: - Cross-Field Length Check

    @Test
    fun testCrossFieldLengthCheck() {
        val markdown = """
            ??? title
            placeholder: Title
            ???

            ??? bio
            rule: length <= length(title) -> "Bio must be longer than job title."
            ???
        """.trimIndent()

        val sameLength = validate(
            markdown,
            mapOf(
                "title" to MarkdownVariable.StringVal("Lead Developer"),
                "bio" to MarkdownVariable.StringVal("Short summary")
            )
        )
        assertEquals("Bio must be longer than job title.", sameLength["bio"])

        val longerBio = validate(
            markdown,
            mapOf(
                "title" to MarkdownVariable.StringVal("Lead Developer"),
                "bio" to MarkdownVariable.StringVal("Lead developer with over ten years of experience building modern Android and multiplatform apps.")
            )
        )
        assertTrue(longerBio.isEmpty())
    }

    // MARK: - Empty Predicate Context Field

    @Test
    fun testEmptyContextField() {
        val markdown = """
            ??? fullName
            rule: empty -> "Name is required."
            ???
        """.trimIndent()

        val emptyErr = validate(markdown, mapOf("fullName" to MarkdownVariable.StringVal("")))
        assertEquals("Name is required.", emptyErr["fullName"])

        val filledErr = validate(markdown, mapOf("fullName" to MarkdownVariable.StringVal("Jane Doe")))
        assertTrue(filledErr.isEmpty())
    }

    // MARK: - Cross-Field Password Match

    @Test
    fun testCrossFieldPasswordMatch() {
        val markdown = """
            ??? password
            ???

            ??? confirmPassword
            rule: confirmPassword != password -> "Passwords do not match."
            ???
        """.trimIndent()

        val mismatch = validate(
            markdown,
            mapOf(
                "password" to MarkdownVariable.StringVal("secret123"),
                "confirmPassword" to MarkdownVariable.StringVal("secret456")
            )
        )
        assertEquals("Passwords do not match.", mismatch["confirmPassword"])

        val match = validate(
            markdown,
            mapOf(
                "password" to MarkdownVariable.StringVal("secret123"),
                "confirmPassword" to MarkdownVariable.StringVal("secret123")
            )
        )
        assertTrue(match.isEmpty())
    }

    // MARK: - Form Submit Scoping

    @Test
    fun testSubmitScopedValidation() {
        val markdown = """
            ??? fieldA
            required: Field A required.
            ???

            ??? fieldB
            required: Field B required.
            ???
        """.trimIndent()

        // When only fieldA is scoped, missing fieldB does not trigger error
        val scopedErr = validate(
            markdown,
            mapOf("fieldA" to MarkdownVariable.StringVal("Filled"), "fieldB" to MarkdownVariable.StringVal("")),
            submitVariables = listOf("fieldA")
        )
        assertTrue(scopedErr.isEmpty())

        // When all inputs are validated (empty submitVariables)
        val allErr = validate(
            markdown,
            mapOf("fieldA" to MarkdownVariable.StringVal("Filled"), "fieldB" to MarkdownVariable.StringVal("")),
            submitVariables = emptyList()
        )
        assertEquals("Field B required.", allErr["fieldB"])
    }

    // MARK: - Switch Case Inputs Validation

    @Test
    fun testValidationInsideSwitchCaseBranches() {
        val markdown = """
            @step(1)

            ||| switch step
            case 1:
            ??? stepOneField
            required: Step one is required.
            ???

            case 2:
            ??? stepTwoField
            required: Step two is required.
            ???
            |||
        """.trimIndent()

        val errOnStepOne = validate(
            markdown,
            mapOf("step" to MarkdownVariable.NumberVal(1.0), "stepOneField" to MarkdownVariable.StringVal("")),
            submitVariables = listOf("stepOneField")
        )
        assertEquals("Step one is required.", errOnStepOne["stepOneField"])

        val passesWhenFilled = validate(
            markdown,
            mapOf("step" to MarkdownVariable.NumberVal(1.0), "stepOneField" to MarkdownVariable.StringVal("answer")),
            submitVariables = listOf("stepOneField")
        )
        assertTrue(passesWhenFilled.isEmpty())
    }

    // MARK: - Document-Level Validation Rules (///)

    @Test
    fun testDocumentLevelValidationRules() {
        val markdown = """
            /// age: age < 18 -> "Must be at least 18 years old."
            /// terms: terms != "accepted" -> "Must accept terms and conditions."

            ??? age
            typeOf: number
            ???
            ??? terms
            typeOf: text
            ???
        """.trimIndent()

        val minorErr = validate(
            markdown,
            mapOf("age" to MarkdownVariable.NumberVal(16.0), "terms" to MarkdownVariable.StringVal("accepted"))
        )
        assertEquals("Must be at least 18 years old.", minorErr["age"])

        val termsErr = validate(
            markdown,
            mapOf("age" to MarkdownVariable.NumberVal(21.0), "terms" to MarkdownVariable.StringVal("declined"))
        )
        assertEquals("Must accept terms and conditions.", termsErr["terms"])

        val validDoc = validate(
            markdown,
            mapOf("age" to MarkdownVariable.NumberVal(25.0), "terms" to MarkdownVariable.StringVal("accepted"))
        )
        assertTrue(validDoc.isEmpty())
    }
}
