package com.amdui.parser

import com.amdui.entity.MarkdownRuleExpr
import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownRuleExprParserTest {

    // MARK: - Literals and Truthy

    @Test
    fun testBooleanLiterals() {
        val t = MarkdownRuleExprParser.parse("true")
        assertTrue(t is MarkdownRuleExpr.Literal && t.value)
        assertTrue(t.evaluate(emptyMap()))

        val f = MarkdownRuleExprParser.parse("false")
        assertTrue(f is MarkdownRuleExpr.Literal && !f.value)
        assertFalse(f.evaluate(emptyMap()))

        val emptyStr = MarkdownRuleExprParser.parse("")
        assertFalse(emptyStr.evaluate(emptyMap()))
    }

    @Test
    fun testTruthyFieldEvaluation() {
        val expr = MarkdownRuleExprParser.parse("isAgreed")
        assertTrue(expr is MarkdownRuleExpr.Truthy && expr.field == "isAgreed")

        assertFalse(expr.evaluate(emptyMap()))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.BoolVal(false))))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.StringVal(""))))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.StringVal("0"))))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.NumberVal(0.0))))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.ArrayVal(emptyList()))))
        assertFalse(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.ObjectVal(emptyMap()))))

        assertTrue(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.BoolVal(true))))
        assertTrue(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.StringVal("yes"))))
        assertTrue(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.NumberVal(1.0))))
        assertTrue(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("item"))))))
        assertTrue(expr.evaluate(mapOf("isAgreed" to MarkdownVariable.ObjectVal(mapOf("k" to MarkdownVariable.StringVal("v"))))))
    }

    // MARK: - Logical Operators (AND, OR, NOT)

    @Test
    fun testLogicalAndOrNot() {
        val andExpr = MarkdownRuleExprParser.parse("hasLicense && hasInsurance")
        assertTrue(andExpr is MarkdownRuleExpr.And)
        assertFalse(andExpr.evaluate(mapOf("hasLicense" to MarkdownVariable.BoolVal(true), "hasInsurance" to MarkdownVariable.BoolVal(false))))
        assertTrue(andExpr.evaluate(mapOf("hasLicense" to MarkdownVariable.BoolVal(true), "hasInsurance" to MarkdownVariable.BoolVal(true))))

        val andWordExpr = MarkdownRuleExprParser.parse("hasLicense and hasInsurance")
        assertTrue(andWordExpr is MarkdownRuleExpr.And)
        assertTrue(andWordExpr.evaluate(mapOf("hasLicense" to MarkdownVariable.BoolVal(true), "hasInsurance" to MarkdownVariable.BoolVal(true))))

        val orExpr = MarkdownRuleExprParser.parse("isStudent || isVeteran")
        assertTrue(orExpr is MarkdownRuleExpr.Or)
        assertTrue(orExpr.evaluate(mapOf("isStudent" to MarkdownVariable.BoolVal(true), "isVeteran" to MarkdownVariable.BoolVal(false))))
        assertFalse(orExpr.evaluate(mapOf("isStudent" to MarkdownVariable.BoolVal(false), "isVeteran" to MarkdownVariable.BoolVal(false))))

        val orWordExpr = MarkdownRuleExprParser.parse("isStudent or isVeteran")
        assertTrue(orWordExpr is MarkdownRuleExpr.Or)
        assertTrue(orWordExpr.evaluate(mapOf("isStudent" to MarkdownVariable.BoolVal(false), "isVeteran" to MarkdownVariable.BoolVal(true))))

        val notBang = MarkdownRuleExprParser.parse("!isLocked")
        assertTrue(notBang is MarkdownRuleExpr.Not)
        assertTrue(notBang.evaluate(mapOf("isLocked" to MarkdownVariable.BoolVal(false))))
        assertFalse(notBang.evaluate(mapOf("isLocked" to MarkdownVariable.BoolVal(true))))

        val notWord = MarkdownRuleExprParser.parse("not isLocked")
        assertTrue(notWord is MarkdownRuleExpr.Not)
        assertTrue(notWord.evaluate(mapOf("isLocked" to MarkdownVariable.BoolVal(false))))
    }

    @Test
    fun testOperatorPrecedenceAndParentheses() {
        // "a || b && c" -> Or(a, And(b, c))
        val expr1 = MarkdownRuleExprParser.parse("a || b && c")
        val state1 = mapOf(
            "a" to MarkdownVariable.BoolVal(false),
            "b" to MarkdownVariable.BoolVal(true),
            "c" to MarkdownVariable.BoolVal(true)
        )
        assertTrue(expr1.evaluate(state1))

        // "(a || b) && c"
        val expr2 = MarkdownRuleExprParser.parse("(a || b) && c")
        val state2 = mapOf(
            "a" to MarkdownVariable.BoolVal(true),
            "b" to MarkdownVariable.BoolVal(false),
            "c" to MarkdownVariable.BoolVal(false)
        )
        assertFalse(expr2.evaluate(state2))
    }

    // MARK: - Equality & Inequality

    @Test
    fun testEqualityAndInequality() {
        val eq = MarkdownRuleExprParser.parse("status == 'active'")
        assertTrue(eq.evaluate(mapOf("status" to MarkdownVariable.StringVal("active"))))
        assertFalse(eq.evaluate(mapOf("status" to MarkdownVariable.StringVal("pending"))))

        val eqSingle = MarkdownRuleExprParser.parse("status = \"active\"")
        assertTrue(eqSingle.evaluate(mapOf("status" to MarkdownVariable.StringVal("active"))))

        val neq = MarkdownRuleExprParser.parse("role != 'admin'")
        assertTrue(neq.evaluate(mapOf("role" to MarkdownVariable.StringVal("user"))))
        assertFalse(neq.evaluate(mapOf("role" to MarkdownVariable.StringVal("admin"))))
    }

    // MARK: - Numeric Comparisons

    @Test
    fun testNumericComparisons() {
        val gte = MarkdownRuleExprParser.parse("age >= 18")
        assertTrue(gte.evaluate(mapOf("age" to MarkdownVariable.NumberVal(18.0))))
        assertTrue(gte.evaluate(mapOf("age" to MarkdownVariable.NumberVal(21.0))))
        assertFalse(gte.evaluate(mapOf("age" to MarkdownVariable.NumberVal(17.9))))

        val lt = MarkdownRuleExprParser.parse("temperature < 32")
        assertTrue(lt.evaluate(mapOf("temperature" to MarkdownVariable.NumberVal(31.5))))
        assertFalse(lt.evaluate(mapOf("temperature" to MarkdownVariable.NumberVal(32.0))))

        val lte = MarkdownRuleExprParser.parse("score <= 100")
        assertTrue(lte.evaluate(mapOf("score" to MarkdownVariable.NumberVal(100.0))))
        assertFalse(lte.evaluate(mapOf("score" to MarkdownVariable.NumberVal(100.1))))

        val gt = MarkdownRuleExprParser.parse("points > 50")
        assertTrue(gt.evaluate(mapOf("points" to MarkdownVariable.NumberVal(51.0))))
        assertFalse(gt.evaluate(mapOf("points" to MarkdownVariable.NumberVal(50.0))))
    }

    // MARK: - Selection Count (#)

    @Test
    fun testSelectionCountOperators() {
        val countGte = MarkdownRuleExprParser.parse("skills# >= 2")
        val stateTwo = mapOf("skills" to MarkdownVariable.ArrayVal(listOf(
            MarkdownVariable.StringVal("Swift"),
            MarkdownVariable.StringVal("Kotlin")
        )))
        assertTrue(countGte.evaluate(stateTwo))

        val stateOne = mapOf("skills" to MarkdownVariable.ArrayVal(listOf(
            MarkdownVariable.StringVal("Swift")
        )))
        assertFalse(countGte.evaluate(stateOne))

        val countLte = MarkdownRuleExprParser.parse("tags# <= 3")
        assertTrue(countLte.evaluate(stateTwo))

        val countEq = MarkdownRuleExprParser.parse("skills# == 2")
        assertTrue(countEq.evaluate(stateTwo))
        assertFalse(countEq.evaluate(stateOne))

        val countNeq = MarkdownRuleExprParser.parse("skills# != 0")
        assertTrue(countNeq.evaluate(stateOne))
        assertFalse(countNeq.evaluate(mapOf("skills" to MarkdownVariable.ArrayVal(emptyList()))))
    }

    // MARK: - Set Membership (InSet)

    @Test
    fun testSetMembership() {
        val inSet = MarkdownRuleExprParser.parse("role in [admin, superuser, editor]")
        assertTrue(inSet.evaluate(mapOf("role" to MarkdownVariable.StringVal("admin"))))
        assertTrue(inSet.evaluate(mapOf("role" to MarkdownVariable.StringVal("editor"))))
        assertFalse(inSet.evaluate(mapOf("role" to MarkdownVariable.StringVal("viewer"))))

        val inSetArr = MarkdownRuleExprParser.parse("selected = [optA, optB]")
        assertTrue(inSetArr.evaluate(mapOf("selected" to MarkdownVariable.StringVal("optA"))))
        assertFalse(inSetArr.evaluate(mapOf("selected" to MarkdownVariable.StringVal("optC"))))
    }

    // MARK: - Regex Matching

    @Test
    fun testRegexMatching() {
        val regex = MarkdownRuleExprParser.parse("email ~= ^[^@]+@[^@]+\\.[^@]+$")
        assertTrue(regex.evaluate(mapOf("email" to MarkdownVariable.StringVal("user@example.com"))))
        assertFalse(regex.evaluate(mapOf("email" to MarkdownVariable.StringVal("invalid-email"))))

        val matchesCall = MarkdownRuleExprParser.parse("matches(\"^[0-9]+$\")", contextField = "zipCode")
        assertTrue(matchesCall.evaluate(mapOf("zipCode" to MarkdownVariable.StringVal("94103"))))
        assertFalse(matchesCall.evaluate(mapOf("zipCode" to MarkdownVariable.StringVal("94103-1234"))))

        val notMatches = MarkdownRuleExprParser.parse("!matches(\"^[a-zA-Z ]+$\")", contextField = "name")
        // Digits fail regex match, so !matches is true (triggers rule error)
        assertTrue(notMatches.evaluate(mapOf("name" to MarkdownVariable.StringVal("DevOps 123"))))
        // Plain letters pass regex match, so !matches is false (no error)
        assertFalse(notMatches.evaluate(mapOf("name" to MarkdownVariable.StringVal("Jane Doe"))))
    }

    // MARK: - Empty Predicate

    @Test
    fun testEmptyPredicate() {
        val emptyBare = MarkdownRuleExprParser.parse("empty", contextField = "username")
        assertTrue(emptyBare.evaluate(mapOf("username" to MarkdownVariable.StringVal(""))))
        assertFalse(emptyBare.evaluate(mapOf("username" to MarkdownVariable.StringVal("anand"))))

        val emptyParens = MarkdownRuleExprParser.parse("empty()", contextField = "username")
        assertTrue(emptyParens.evaluate(mapOf("username" to MarkdownVariable.StringVal(""))))

        val emptyNamed = MarkdownRuleExprParser.parse("empty(bio)")
        assertTrue(emptyNamed.evaluate(mapOf("bio" to MarkdownVariable.StringVal(""))))
        assertFalse(emptyNamed.evaluate(mapOf("bio" to MarkdownVariable.StringVal("Developer"))))
    }

    // MARK: - Length Comparisons

    @Test
    fun testLengthComparisons() {
        val lenLT = MarkdownRuleExprParser.parse("length < 3", contextField = "title")
        assertTrue(lenLT.evaluate(mapOf("title" to MarkdownVariable.StringVal("VP"))))
        assertFalse(lenLT.evaluate(mapOf("title" to MarkdownVariable.StringVal("Manager"))))

        val lenGT = MarkdownRuleExprParser.parse("length > 30", contextField = "title")
        assertTrue(lenGT.evaluate(mapOf("title" to MarkdownVariable.StringVal("A".repeat(35)))))
        assertFalse(lenGT.evaluate(mapOf("title" to MarkdownVariable.StringVal("Short Title"))))

        val lenNamed = MarkdownRuleExprParser.parse("length(skills) < 2")
        assertTrue(lenNamed.evaluate(mapOf("skills" to MarkdownVariable.ArrayVal(listOf(MarkdownVariable.StringVal("Swift"))))))
        assertFalse(lenNamed.evaluate(mapOf("skills" to MarkdownVariable.ArrayVal(listOf(
            MarkdownVariable.StringVal("Swift"),
            MarkdownVariable.StringVal("Kotlin")
        )))))

        val lenCrossField = MarkdownRuleExprParser.parse("length <= length(title)", contextField = "bio")
        assertTrue(lenCrossField.evaluate(mapOf(
            "title" to MarkdownVariable.StringVal("Senior Engineer"),
            "bio" to MarkdownVariable.StringVal("Short")
        )))
        assertFalse(lenCrossField.evaluate(mapOf(
            "title" to MarkdownVariable.StringVal("VP"),
            "bio" to MarkdownVariable.StringVal("Extensive description of career")
        )))
    }

    // MARK: - Cross-Field Equality & Inequality

    @Test
    fun testCrossFieldComparisons() {
        val atEq = MarkdownRuleExprParser.parse("confirmPassword == @password")
        assertTrue(atEq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret123")
        )))
        assertFalse(atEq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret456")
        )))

        val atNeq = MarkdownRuleExprParser.parse("confirmPassword != @password")
        assertTrue(atNeq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret456")
        )))
        assertFalse(atNeq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret123")
        )))

        // Bare identifier without @ resolves against state dictionary
        val bareNeq = MarkdownRuleExprParser.parse("confirmPassword != password")
        assertTrue(bareNeq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret456")
        )))
        assertFalse(bareNeq.evaluate(mapOf(
            "password" to MarkdownVariable.StringVal("secret123"),
            "confirmPassword" to MarkdownVariable.StringVal("secret123")
        )))
    }

    // MARK: - Referenced Fields

    @Test
    fun testReferencedFieldsExtraction() {
        val expr = MarkdownRuleExprParser.parse("age >= 18 && (country == 'US' || country == @fallbackCountry)")
        val fields = expr.referencedFields()
        assertTrue(fields.contains("age"))
        assertTrue(fields.contains("country"))
        assertTrue(fields.contains("fallbackCountry"))
        assertEquals(3, fields.size)
    }
}

