package app.strata.core.finance

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AmountCalculatorTest {
    @Test
    fun evaluatesPositiveExpressionsAndRejectsInvalid() {
        assertEquals(50_000L, AmountCalculator.evaluateAmountExpression("500"))
        assertEquals(50_500L, AmountCalculator.evaluateAmountExpression("=320+185"))
        assertEquals(155_050L, AmountCalculator.evaluateAmountExpression("1200 + 350.50"))
        assertEquals(20_000L, AmountCalculator.evaluateAmountExpression("100,25 + 99,75"))
        assertEquals(10_000L, AmountCalculator.evaluateAmountExpression("(100 + 50) * 2 / 3"))

        assertNull(AmountCalculator.evaluateAmountExpression(""))
        assertNull(AmountCalculator.evaluateAmountExpression("0"))
        assertNull(AmountCalculator.evaluateAmountExpression("100 - 200"))
        assertNull(AmountCalculator.evaluateAmountExpression("100 / 0"))
        assertNull(AmountCalculator.evaluateAmountExpression("alert(1)"))
        assertNull(AmountCalculator.evaluateAmountExpression("100 +"))
    }

    @Test
    fun evaluatesSignedExpressions() {
        assertEquals(0L, AmountCalculator.evaluateSignedAmountExpression("0"))
        assertEquals(0L, AmountCalculator.evaluateSignedAmountExpression("-0"))
        assertEquals(-1_500_000L, AmountCalculator.evaluateSignedAmountExpression("-15000"))
        assertEquals(-15_050L, AmountCalculator.evaluateSignedAmountExpression("=100 - 250.50"))
        assertEquals(50_500L, AmountCalculator.evaluateSignedAmountExpression("=320+185"))
        assertNull(AmountCalculator.evaluateSignedAmountExpression("100 / 0"))
        assertNull(AmountCalculator.evaluateSignedAmountExpression("alert(1)"))
    }
}
