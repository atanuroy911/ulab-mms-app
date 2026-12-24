package bd.edu.ulab.mms.data

import kotlin.math.abs
import kotlin.math.pow

/** What a pocket calculator works out from its screen: "2(3+4)^2", "sin(30)", "5!", "√16", "20%". Null: not a sum. */
fun calculate(text: String, degrees: Boolean = true, answer: Double = 0.0): Double? = try {
    Sum(text.replace(Regex("\\s"), "").lowercase(), degrees, answer).run { value().takeIf { done && it.isFinite() } }
} catch (_: IllegalArgumentException) {
    null
}

private class Sum(private val s: String, private val degrees: Boolean, private val answer: Double) {
    private var at = 0
    private var depth = 0
    val done get() = at == s.length

    private fun eat(vararg any: String): String? = any.firstOrNull { s.startsWith(it, at) }?.also { at += it.length }

    fun value(): Double {
        require(++depth < 100)
        var v = product()
        while (true) v = when (eat("+", "-", "−")) { "+" -> v + product(); null -> { depth--; return v }; else -> v - product() }
    }

    private fun product(): Double {
        var v = signed()
        while (true) {
            v = when {
                eat("*", "×") != null -> v * signed()
                eat("/", "÷") != null -> v / signed()
                // 2π, 3(4), 2√9
                at < s.length && (s[at].isLetter() || s[at] in "(√π") -> v * power()
                else -> return v
            }
        }
    }

    // -3^2 is -9, and 2^-1 is a half.
    private fun signed(): Double = when (eat("-", "−", "+")) { null -> power(); "+" -> signed(); else -> -signed() }

    private fun power(): Double {
        val v = after()
        return if (eat("^") != null) v.pow(signed()) else v
    }

    private fun after(): Double {
        var v = one()
        while (true) v = when (eat("!", "%", "²")) { "!" -> factorial(v); "%" -> v / 100; "²" -> v * v; else -> return v }
    }

    private fun one(): Double {
        Regex("(\\d+\\.?\\d*|\\.\\d+)(e[+-]?\\d+)?").matchAt(s, at)?.let { at = it.range.last + 1; return it.value.toDouble() }
        if (eat("(") != null) return value().also { close() }
        if (eat("√") != null) return kotlin.math.sqrt(after())
        // Longer names first: "asin" before "a", "exp" before "e".
        val name = eat("asin", "acos", "atan", "sin", "cos", "tan", "sqrt", "log", "ln", "exp", "abs", "ans", "pi", "π", "e")
        return when (name) {
            null -> throw IllegalArgumentException()
            "pi", "π" -> Math.PI
            "e" -> Math.E
            "ans" -> answer
            else -> { require(eat("(") != null); use(name, value()).also { close() } }
        }
    }

    // A bracket left open at the end is closed, as calculators do.
    private fun close() = require(eat(")") != null || done)

    private fun use(name: String, x: Double): Double {
        val turn = if (degrees) Math.PI / 180 else 1.0
        return when (name) {
            "sin" -> tidy(kotlin.math.sin(x * turn))
            "cos" -> tidy(kotlin.math.cos(x * turn))
            "tan" -> { val c = tidy(kotlin.math.cos(x * turn)); if (c == 0.0) Double.NaN else tidy(kotlin.math.sin(x * turn)) / c }
            "asin" -> kotlin.math.asin(x) / turn
            "acos" -> kotlin.math.acos(x) / turn
            "atan" -> kotlin.math.atan(x) / turn
            "sqrt" -> kotlin.math.sqrt(x)
            "log" -> kotlin.math.log10(x)
            "ln" -> kotlin.math.ln(x)
            "exp" -> kotlin.math.exp(x)
            else -> abs(x)
        }
    }

    /** sin 180° is 0, not 0.0000000000000001. */
    private fun tidy(x: Double) = if (abs(x) < 1e-15) 0.0 else x

    private fun factorial(n: Double): Double {
        require(n >= 0 && n <= 170 && n == kotlin.math.floor(n))
        return (2..n.toInt()).fold(1.0) { a, b -> a * b }
    }
}

/** Ten figures, without trailing noise: 0.1+0.2 is 0.3. */
fun calculated(n: Double): String {
    if (n == 0.0) return "0"
    if (abs(n) >= 1e12 || abs(n) < 1e-6) return String.format(java.util.Locale.US, "%.8e", n).replace(Regex("\\.?0*e\\+?"), "e").replace(Regex("e(-?)0+(\\d)"), "e$1$2")
    return java.math.BigDecimal(n).round(java.math.MathContext(10)).stripTrailingZeros().toPlainString()
}
