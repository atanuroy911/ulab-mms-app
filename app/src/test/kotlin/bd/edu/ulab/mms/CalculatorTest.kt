package bd.edu.ulab.mms

import bd.edu.ulab.mms.data.calculate
import bd.edu.ulab.mms.data.calculated
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalculatorTest {
    private fun sum(text: String, answer: Double = 0.0) = calculate(text, answer = answer)?.let(::calculated)

    @Test fun `works out sums in the usual order`() {
        mapOf(
            "1+2*3" to "7", "(1+2)*3" to "9", "10-2-3" to "5", "2^3^2" to "512", "-3^2" to "-9", "2^-1" to "0.5", "8/4/2" to "1", "0.1+0.2" to "0.3", "2(3+4)" to "14",
            "2π" to "6.283185307", "√16" to "4", "2√9" to "6", "5!" to "120", "20%" to "0.2", "50×20%" to "10", "3²" to "9", "1÷4" to "0.25", "7−9" to "-2", "2*-3" to "-6", "1e3+1" to "1001", ".5+.5" to "1",
        ).forEach { (text, want) -> assertEquals(text, want, sum(text)) }
    }

    @Test fun `knows its functions`() {
        mapOf("sin(30)" to "0.5", "cos(60)" to "0.5", "sin(180)" to "0", "tan(45)" to "1", "asin(1)" to "90", "log(1000)" to "3", "ln(e)" to "1", "sqrt(2" to "1.414213562", "exp(0)" to "1", "abs(-4)" to "4", "2sin(90)" to "2")
            .forEach { (text, want) -> assertEquals(text, want, sum(text)) }
        assertEquals("1", calculate("sin(π/2)", degrees = false)?.let(::calculated))
        assertEquals("12", sum("ans*2", 6.0))
    }

    @Test fun `says when it is not a sum`() {
        listOf("", "1+", "1/0", "tan(90)", "√(0-1)", "(", "3.5!", "171!", "abc", "1..2", "sin", "2)").forEach { assertNull(it, calculate(it)) }
        assertNull(calculate("(".repeat(5000)))
    }

    @Test fun `writes very large and small numbers`() {
        assertEquals("1e20", calculated(1e20)); assertEquals("1.5e-9", calculated(1.5e-9)); assertEquals("123456.789", calculated(123456.789)); assertEquals("0", calculated(-0.0))
    }
}
