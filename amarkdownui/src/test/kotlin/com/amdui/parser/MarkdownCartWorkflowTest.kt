package com.amdui.parser

import com.amdui.entity.MarkdownVariable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MarkdownCartWorkflowTest {

    @Test
    fun testCartArithmeticWorkflow() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "headphonePrice" to MarkdownVariable.NumberVal(199.00),
            "headphoneQty" to MarkdownVariable.NumberVal(1.0),
            "cablePrice" to MarkdownVariable.NumberVal(29.00),
            "cableQty" to MarkdownVariable.NumberVal(1.0),
            "walletPrice" to MarkdownVariable.NumberVal(60.00),
            "walletQty" to MarkdownVariable.NumberVal(1.0),
            "shippingFee" to MarkdownVariable.NumberVal(0.00)
        )

        val subtotalExpr = "headphonePrice * headphoneQty + cablePrice * cableQty + walletPrice * walletQty"
        val taxExpr = "($subtotalExpr) * 8.25%"
        val totalExpr = "($subtotalExpr) * 1.0825 + shippingFee"

        // Initial total: 199 + 29 + 60 = 288, tax = 23.76, total = 311.76
        assertEquals(288.00, MarkdownArithmeticEvaluator.evaluate(subtotalExpr, state) ?: 0.0, 0.001)
        val initialTax = MarkdownArithmeticEvaluator.evaluate(taxExpr, state)!!
        assertEquals(23.76, initialTax, 0.001)
        val initialTotal = MarkdownArithmeticEvaluator.evaluate(totalExpr, state)!!
        assertEquals(311.76, initialTotal, 0.001)

        // Increment headphoneQty: headphoneQty = headphoneQty + 1 (1 -> 2)
        val newHeadphoneQty = MarkdownArithmeticEvaluator.evaluate("headphoneQty + 1", state)!!
        state["headphoneQty"] = MarkdownVariable.NumberVal(newHeadphoneQty)
        assertEquals(2.0, state["headphoneQty"]?.asNumber() ?: 0.0, 0.001)
        assertEquals(487.00, MarkdownArithmeticEvaluator.evaluate(subtotalExpr, state) ?: 0.0, 0.001)

        // Decrement cableQty: cableQty = cableQty - 1 (1 -> 0)
        val newCableQty = MarkdownArithmeticEvaluator.evaluate("cableQty - 1", state)!!
        state["cableQty"] = MarkdownVariable.NumberVal(newCableQty)
        assertEquals(0.0, state["cableQty"]?.asNumber() ?: 0.0, 0.001)
        assertEquals(458.00, MarkdownArithmeticEvaluator.evaluate(subtotalExpr, state) ?: 0.0, 0.001)

        // Remove wallet: set walletQty = 0
        state["walletQty"] = MarkdownVariable.NumberVal(0.0)
        assertEquals(398.00, MarkdownArithmeticEvaluator.evaluate(subtotalExpr, state) ?: 0.0, 0.001)

        // Total for 2 headphones only: 398 * 1.0825 = 430.835
        val finalTotal = MarkdownArithmeticEvaluator.evaluate(totalExpr, state)!!
        assertEquals(430.835, finalTotal, 0.001)
    }

    @Test
    fun testDeliveryMethodUpdatesShippingFeeAndTotal() {
        val feeCaseExpr = "case(shippingOption, shipExpress: 15.00, shipSameDay: 25.00, 0.00)"
        val nameCaseExpr = "case(shippingOption, shipExpress: 'Express Courier (1–2 Days)', shipSameDay: 'Same-Day Priority Dispatch', 'Standard Ground (3–5 Days)')"
        val ternaryExpr = "shippingOption == 'shipExpress' ? 15.00 : (shippingOption == 'shipSameDay' ? 25.00 : 0.00)"

        val state = mutableMapOf<String, MarkdownVariable>(
            "shippingOption" to MarkdownVariable.StringVal("shipGround"),
            "shippingFee" to MarkdownVariable.StringVal(feeCaseExpr),
            "shippingMethodName" to MarkdownVariable.StringVal(nameCaseExpr),
            "headphonePrice" to MarkdownVariable.NumberVal(199.00),
            "headphoneQty" to MarkdownVariable.NumberVal(1.0),
            "cablePrice" to MarkdownVariable.NumberVal(29.00),
            "cableQty" to MarkdownVariable.NumberVal(1.0),
            "walletPrice" to MarkdownVariable.NumberVal(60.00),
            "walletQty" to MarkdownVariable.NumberVal(1.0)
        )

        val totalExpr = "(headphonePrice * headphoneQty + cablePrice * cableQty + walletPrice * walletQty) * 1.0825 + shippingFee"

        // Initial ground shipping: $0.00, total = $311.76
        assertEquals(0.00, MarkdownArithmeticEvaluator.evaluate("shippingFee", state) ?: 0.0, 0.001)
        assertEquals(0.00, MarkdownArithmeticEvaluator.evaluate(ternaryExpr, state) ?: 0.0, 0.001)
        assertEquals("Standard Ground (3–5 Days)", MarkdownArithmeticEvaluator.evaluateString(nameCaseExpr, state))
        val initialTotal = MarkdownArithmeticEvaluator.evaluate(totalExpr, state)!!
        assertEquals(311.76, initialTotal, 0.001)

        // Select Express Courier (+$15.00)
        state["shippingOption"] = MarkdownVariable.StringVal("shipExpress")
        assertEquals(15.00, MarkdownArithmeticEvaluator.evaluate("shippingFee", state) ?: 0.0, 0.001)
        assertEquals(15.00, MarkdownArithmeticEvaluator.evaluate(ternaryExpr, state) ?: 0.0, 0.001)
        assertEquals("Express Courier (1–2 Days)", MarkdownArithmeticEvaluator.evaluateString(nameCaseExpr, state))
        val expressTotal = MarkdownArithmeticEvaluator.evaluate(totalExpr, state)!!
        assertEquals(326.76, expressTotal, 0.001)

        // Select Same-Day Priority Dispatch (+$25.00)
        state["shippingOption"] = MarkdownVariable.StringVal("shipSameDay")
        assertEquals(25.00, MarkdownArithmeticEvaluator.evaluate("shippingFee", state) ?: 0.0, 0.001)
        assertEquals(25.00, MarkdownArithmeticEvaluator.evaluate(ternaryExpr, state) ?: 0.0, 0.001)
        assertEquals("Same-Day Priority Dispatch", MarkdownArithmeticEvaluator.evaluateString(nameCaseExpr, state))
        val sameDayTotal = MarkdownArithmeticEvaluator.evaluate(totalExpr, state)!!
        assertEquals(336.76, sameDayTotal, 0.001)
    }

    @Test
    fun testComputedFormulasSubtotalTaxTotal() {
        val state = mutableMapOf<String, MarkdownVariable>(
            "headphonePrice" to MarkdownVariable.NumberVal(199.00),
            "headphoneQty" to MarkdownVariable.NumberVal(1.0),
            "cablePrice" to MarkdownVariable.NumberVal(29.00),
            "cableQty" to MarkdownVariable.NumberVal(1.0),
            "walletPrice" to MarkdownVariable.NumberVal(60.00),
            "walletQty" to MarkdownVariable.NumberVal(1.0),
            "shippingOption" to MarkdownVariable.StringVal("shipGround"),
            "shippingFee" to MarkdownVariable.StringVal("case(shippingOption, shipExpress: 15.00, shipSameDay: 25.00, 0.00)"),
            "subtotal" to MarkdownVariable.StringVal("headphonePrice * headphoneQty + cablePrice * cableQty + walletPrice * walletQty"),
            "tax" to MarkdownVariable.StringVal("subtotal * 8.25%"),
            "total" to MarkdownVariable.StringVal("subtotal + tax + shippingFee"),
            "itemCount" to MarkdownVariable.StringVal("headphoneQty + cableQty + walletQty")
        )

        assertEquals(288.00, MarkdownArithmeticEvaluator.evaluate("subtotal", state) ?: 0.0, 0.001)
        assertEquals(23.76, MarkdownArithmeticEvaluator.evaluate("tax", state) ?: 0.0, 0.001)
        assertEquals(311.76, MarkdownArithmeticEvaluator.evaluate("total", state) ?: 0.0, 0.001)
        assertEquals(3.0, MarkdownArithmeticEvaluator.evaluate("itemCount", state) ?: 0.0, 0.001)

        // Switch to express courier (+$15.00)
        state["shippingOption"] = MarkdownVariable.StringVal("shipExpress")
        assertEquals(15.00, MarkdownArithmeticEvaluator.evaluate("shippingFee", state) ?: 0.0, 0.001)
        assertEquals(326.76, MarkdownArithmeticEvaluator.evaluate("total", state) ?: 0.0, 0.001)

        // Increase headphone quantity (+$199.00)
        state["headphoneQty"] = MarkdownVariable.NumberVal(2.0)
        assertEquals(4.0, MarkdownArithmeticEvaluator.evaluate("itemCount", state) ?: 0.0, 0.001)
        assertEquals(487.00, MarkdownArithmeticEvaluator.evaluate("subtotal", state) ?: 0.0, 0.001)
        assertEquals(40.1775, MarkdownArithmeticEvaluator.evaluate("tax", state) ?: 0.0, 0.001)
        assertEquals(542.1775, MarkdownArithmeticEvaluator.evaluate("total", state) ?: 0.0, 0.001)
    }
}

