package com.amdui.parser

import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MarkdownArithmeticEvaluatorTest {

    // MARK: - Basic Arithmetic Operations

    @Test
    fun testAdditionAndSubtraction() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(5.0, MarkdownArithmeticEvaluator.evaluate("2 + 3", state) ?: 0.0, 0.001)
        assertEquals(6.0, MarkdownArithmeticEvaluator.evaluate("10 - 4", state) ?: 0.0, 0.001)
        assertEquals(4.0, MarkdownArithmeticEvaluator.evaluate("10 - 4 - 2", state) ?: 0.0, 0.001)
        assertEquals(3.75, MarkdownArithmeticEvaluator.evaluate("1.5 + 2.25", state) ?: 0.0, 0.001)
    }

    @Test
    fun testMultiplicationAndDivision() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(12.0, MarkdownArithmeticEvaluator.evaluate("3 * 4", state) ?: 0.0, 0.001)
        assertEquals(5.0, MarkdownArithmeticEvaluator.evaluate("20 / 4", state) ?: 0.0, 0.001)
        assertEquals(10.0, MarkdownArithmeticEvaluator.evaluate("2.5 * 4", state) ?: 0.0, 0.001)
        assertEquals(3.5, MarkdownArithmeticEvaluator.evaluate("7 / 2", state) ?: 0.0, 0.001)
    }

    @Test
    fun testOperatorPrecedence() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(14.0, MarkdownArithmeticEvaluator.evaluate("2 + 3 * 4", state) ?: 0.0, 0.001)
        assertEquals(20.0, MarkdownArithmeticEvaluator.evaluate("(2 + 3) * 4", state) ?: 0.0, 0.001)
        assertEquals(50.0, MarkdownArithmeticEvaluator.evaluate("100 - 10 * 5", state) ?: 0.0, 0.001)
        assertEquals(450.0, MarkdownArithmeticEvaluator.evaluate("(100 - 10) * 5", state) ?: 0.0, 0.001)
    }

    @Test
    fun testUnaryOperators() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(5.0, MarkdownArithmeticEvaluator.evaluate("-5 + 10", state) ?: 0.0, 0.001)
        assertEquals(15.0, MarkdownArithmeticEvaluator.evaluate("+5 + 10", state) ?: 0.0, 0.001)
        assertEquals(-5.0, MarkdownArithmeticEvaluator.evaluate("-(2 + 3)", state) ?: 0.0, 0.001)
    }

    // MARK: - Modulo and Percentage

    @Test
    fun testModulo() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(1.0, MarkdownArithmeticEvaluator.evaluate("10 % 3", state) ?: 0.0, 0.001)
        assertEquals(4.0, MarkdownArithmeticEvaluator.evaluate("14 mod 5", state) ?: 0.0, 0.001)
        assertEquals(0.0, MarkdownArithmeticEvaluator.evaluate("20 % 5", state) ?: 0.0, 0.001)
    }

    @Test
    fun testDivisionByZeroSafety() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(0.0, MarkdownArithmeticEvaluator.evaluate("10 / 0", state) ?: 0.0, 0.001)
        assertEquals(0.0, MarkdownArithmeticEvaluator.evaluate("10 % 0", state) ?: 0.0, 0.001)
    }

    @Test
    fun testPercentageOperations() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(0.15, MarkdownArithmeticEvaluator.evaluate("15%", state) ?: 0.0, 0.001)
        assertEquals(15.0, MarkdownArithmeticEvaluator.evaluate("100 * 15%", state) ?: 0.0, 0.001)
        assertEquals(16.5, MarkdownArithmeticEvaluator.evaluate("200 * 8.25%", state) ?: 0.0, 0.001)
        assertEquals(80.0, MarkdownArithmeticEvaluator.evaluate("100 - (100 * 20%)", state) ?: 0.0, 0.001)
    }

    // MARK: - State Variable Lookup & Computed Formulas

    @Test
    fun testArithmeticWithStateVariables() {
        val state = mapOf(
            "headphonePrice" to MarkdownVariable.NumberVal(299.99),
            "headphoneQty" to MarkdownVariable.NumberVal(2.0),
            "taxRate" to MarkdownVariable.NumberVal(0.0825),
            "shipping" to MarkdownVariable.NumberVal(15.00)
        )

        val itemTotal = MarkdownArithmeticEvaluator.evaluate("headphonePrice * headphoneQty", state)
        assertNotNull(itemTotal)
        assertEquals(599.98, itemTotal!!, 0.001)

        val tax = MarkdownArithmeticEvaluator.evaluate("headphonePrice * headphoneQty * taxRate", state)
        assertNotNull(tax)
        assertEquals(49.49835, tax!!, 0.001)

        val grandTotal = MarkdownArithmeticEvaluator.evaluate("(headphonePrice * headphoneQty) + shipping", state)
        assertNotNull(grandTotal)
        assertEquals(614.98, grandTotal!!, 0.001)
    }

    @Test
    fun testRecursiveFormulaEvaluation() {
        val state = mapOf(
            "headphonePrice" to MarkdownVariable.NumberVal(199.00),
            "headphoneQty" to MarkdownVariable.NumberVal(1.0),
            "cablePrice" to MarkdownVariable.NumberVal(29.00),
            "cableQty" to MarkdownVariable.NumberVal(1.0),
            "walletPrice" to MarkdownVariable.NumberVal(60.00),
            "walletQty" to MarkdownVariable.NumberVal(1.0),
            "shippingFee" to MarkdownVariable.NumberVal(15.00),
            "subtotal" to MarkdownVariable.StringVal("headphonePrice * headphoneQty + cablePrice * cableQty + walletPrice * walletQty"),
            "tax" to MarkdownVariable.StringVal("subtotal * 8.25%"),
            "total" to MarkdownVariable.StringVal("subtotal + tax + shippingFee")
        )

        val sub = MarkdownArithmeticEvaluator.evaluate("subtotal", state)
        assertEquals(288.00, sub ?: 0.0, 0.001)

        val taxVal = MarkdownArithmeticEvaluator.evaluate("tax", state)
        assertEquals(23.76, taxVal ?: 0.0, 0.001)

        val totalVal = MarkdownArithmeticEvaluator.evaluate("total", state)
        assertEquals(326.76, totalVal ?: 0.0, 0.001)
    }

    // MARK: - Safe Identification of Non-Arithmetic Strings

    @Test
    fun testNonArithmeticSafety() {
        assertFalse(MarkdownArithmeticEvaluator.hasArithmeticOperators("checkout"))
        assertFalse(MarkdownArithmeticEvaluator.hasArithmeticOperators("cart"))
        assertNull(MarkdownArithmeticEvaluator.evaluate("checkout", emptyMap()))
        // Strings with hyphens that are not valid arithmetic expressions should return null
        assertNull(MarkdownArithmeticEvaluator.evaluate("same-day", emptyMap()))
    }

    // MARK: - Math Built-in Functions

    @Test
    fun testMathBuiltinFunctions() {
        val state = emptyMap<String, MarkdownVariable>()
        assertEquals(4.0, MarkdownArithmeticEvaluator.evaluate("round(3.6)", state) ?: 0.0, 0.001)
        assertEquals(3.0, MarkdownArithmeticEvaluator.evaluate("round(3.4)", state) ?: 0.0, 0.001)
        assertEquals(3.0, MarkdownArithmeticEvaluator.evaluate("floor(3.9)", state) ?: 0.0, 0.001)
        assertEquals(4.0, MarkdownArithmeticEvaluator.evaluate("ceil(3.1)", state) ?: 0.0, 0.001)
        assertEquals(15.5, MarkdownArithmeticEvaluator.evaluate("abs(-15.5)", state) ?: 0.0, 0.001)
    }

    // MARK: - Collection Aggregation Properties

    @Test
    fun testCollectionCountProperties() {
        val state = mapOf(
            "tasks" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("t1"), "isCompleted" to MarkdownVariable.BoolVal(true))),
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("t2"), "isCompleted" to MarkdownVariable.BoolVal(false))),
                MarkdownVariable.ObjectVal(mapOf("id" to MarkdownVariable.StringVal("t3"), "isCompleted" to MarkdownVariable.BoolVal(true)))
            ))
        )

        assertEquals(3.0, MarkdownArithmeticEvaluator.evaluate("tasks.count", state) ?: 0.0, 0.001)
        assertEquals(3.0, MarkdownArithmeticEvaluator.evaluate("tasks.length", state) ?: 0.0, 0.001)
        assertEquals(2.0, MarkdownArithmeticEvaluator.evaluate("tasks.completedCount", state) ?: 0.0, 0.001)
        assertEquals(1.0, MarkdownArithmeticEvaluator.evaluate("tasks.pendingCount", state) ?: 0.0, 0.001)
    }

    // MARK: - Conditional Ternary (? :)

    @Test
    fun testTernaryExpressions() {
        val state = mapOf(
            "totalTasks" to MarkdownVariable.NumberVal(3.0),
            "completedTasks" to MarkdownVariable.NumberVal(1.0)
        )

        val progressExpr = "totalTasks > 0 ? (completedTasks / totalTasks) * 100 : 0"
        val progress = MarkdownArithmeticEvaluator.evaluate(progressExpr, state)
        assertNotNull(progress)
        assertEquals(33.333, progress!!, 0.01)

        val emptyTasksState = mapOf(
            "totalTasks" to MarkdownVariable.NumberVal(0.0),
            "completedTasks" to MarkdownVariable.NumberVal(0.0)
        )
        val zeroProgress = MarkdownArithmeticEvaluator.evaluate(progressExpr, emptyTasksState)
        assertEquals(0.0, zeroProgress ?: 0.0, 0.001)
    }

    // MARK: - Case / Switch Calls

    @Test
    fun testCaseExpressionsSubjectBased() {
        val state = mapOf(
            "shippingOption" to MarkdownVariable.StringVal("shipExpress")
        )

        val feeExpr = "case(shippingOption, shipExpress: 15.00, shipSameDay: 25.00, 0.00)"
        assertEquals(15.00, MarkdownArithmeticEvaluator.evaluate(feeExpr, state) ?: 0.0, 0.001)

        val groundState = mapOf("shippingOption" to MarkdownVariable.StringVal("shipGround"))
        assertEquals(0.00, MarkdownArithmeticEvaluator.evaluate(feeExpr, groundState) ?: 0.0, 0.001)

        val nameExpr = "case(shippingOption, shipExpress: 'Express Courier', shipSameDay: 'Same-Day', 'Standard Ground')"
        assertEquals("Express Courier", MarkdownArithmeticEvaluator.evaluateString(nameExpr, state))
        assertEquals("Standard Ground", MarkdownArithmeticEvaluator.evaluateString(nameExpr, groundState))
    }

    // MARK: - Array Subscript Path in Arithmetic

    @Test
    fun testSubscriptPathInArithmetic() {
        val state = mapOf(
            "items" to MarkdownVariable.ArrayVal(listOf(
                MarkdownVariable.ObjectVal(mapOf("price" to MarkdownVariable.NumberVal(49.99), "qty" to MarkdownVariable.NumberVal(2.0))),
                MarkdownVariable.ObjectVal(mapOf("price" to MarkdownVariable.NumberVal(19.99), "qty" to MarkdownVariable.NumberVal(3.0)))
            ))
        )

        val item0Total = MarkdownArithmeticEvaluator.evaluate("items[0].price * items[0].qty", state)
        assertNotNull(item0Total)
        assertEquals(99.98, item0Total!!, 0.001)

        val combined = MarkdownArithmeticEvaluator.evaluate("(items[0].price * items[0].qty) + (items[1].price * items[1].qty)", state)
        assertNotNull(combined)
        assertEquals(159.95, combined!!, 0.001)
    }
}
